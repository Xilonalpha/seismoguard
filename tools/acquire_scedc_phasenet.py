"""Selective historical international FDSN acquisition; no real-time polling.
Requires obspy, numpy. Only manually picked P/S and complete HNZ/HNN/HNE.
"""
import argparse, hashlib, json, time
from pathlib import Path
import numpy as np
from obspy import UTCDateTime
from obspy.core.event import Catalog
from obspy.clients.fdsn import Client
from obspy.clients.fdsn.header import FDSNException, FDSNNoDataException, FDSNInternalServerException, FDSNServiceUnavailableException, FDSNTimeoutException

TRANSIENT=(FDSNInternalServerException,FDSNServiceUnavailableException,FDSNTimeoutException)
def retry(call,*args,**kwargs):
    for attempt in range(3):
        try:
            return call(*args,**kwargs)
        except TRANSIENT as exc:
            print(f'Transient provider error: {type(exc).__name__}; attempt {attempt+1}/3',flush=True)
            if attempt==2: raise
            time.sleep(10*(2**attempt))


def main():
    p=argparse.ArgumentParser(description=__doc__)
    p.add_argument("--start",required=True)
    p.add_argument("--end",required=True)
    p.add_argument("--output",type=Path,required=True)
    p.add_argument("--limit",type=int,default=10)
    p.add_argument("--event-provider",choices=["SCEDC","NCEDC","USGS","GFZ","INGV","GEONET"],default="SCEDC")
    p.add_argument("--waveform-provider",choices=["SCEDC","NCEDC","EARTHSCOPE","GFZ","INGV","GEONET"],default=None)
    p.add_argument("--per-event",type=int,default=4)
    a=p.parse_args()
    if not 1<=a.per_event<=100: p.error("Invalid per-event limit")
    start,end=UTCDateTime(a.start),UTCDateTime(a.end)
    if not 0<end-start<=86400 or not 1<=a.limit<=100:
        p.error("Use at most one day and 100 windows")
    a.output.mkdir(parents=True,exist_ok=False)
    event_client=Client(a.event_provider,timeout=30)
    waveform_provider=a.waveform_provider or ("EARTHSCOPE" if a.event_provider=="USGS" else a.event_provider)
    c=Client('https://service.earthscope.org' if waveform_provider=='EARTHSCOPE' else waveform_provider,timeout=30)
    query=dict(starttime=start,endtime=end,minmagnitude=3)
    capabilities=event_client.services.get("event",{})
    if "limit" in capabilities:
        query["limit"]=20
    else:
        print("Provider does not advertise limit; applying local event cap",flush=True)
    if a.event_provider in ("INGV","GEONET","USGS"):
        summary=retry(event_client.get_events,**query)
        cat=Catalog()
        for event in summary[:20]:
            resource=str(event.resource_id)
            event_id=resource.rstrip("/").rsplit("/",1)[-1]
            if "eventid=" in resource:
                from urllib.parse import urlparse, parse_qs
                event_id=parse_qs(urlparse(resource).query).get("eventid",[event_id])[0]
            options={"eventid":event_id}
            if a.event_provider!="USGS" and "includearrivals" in event_client.services.get("event",{}):
                options["includearrivals"]=True
            try:
                cat.extend(retry(event_client.get_events,**options))
            except FDSNException as exc:
                print(f"Event detail unavailable {event_id}: {type(exc).__name__}",flush=True)
        print(f"Catalog summaries: {len(summary)}; detailed events: {len(cat)}",flush=True)
    else:
        if "includearrivals" in capabilities:
            query["includearrivals"]=True
        cat=retry(event_client.get_events,**query)[:20]
    cat.write(str(a.output/"events.xml"),format="QUAKEML")
    count=0; attempts=0; manual_picks=0; paired_stations=0
    with (a.output/"manifest.jsonl").open("x") as manifest:
        for ev in cat:
            event_count=0
            origin=ev.preferred_origin()
            if origin is None or ev.event_type!="earthquake": continue
            picks={str(x.resource_id):x for x in ev.picks}
            groups={}
            for arrival in origin.arrivals:
                pick=picks.get(str(arrival.pick_id))
                if pick is None or pick.evaluation_mode!="manual" or arrival.phase not in ("P","S"): continue
                w=pick.waveform_id
                if w is None or not w.network_code or not w.station_code: continue
                manual_picks+=1
                key=(w.network_code,w.station_code,w.location_code or "")
                groups.setdefault(key,{}).setdefault(arrival.phase,[]).append(pick)
            for (net,sta,loc),g in groups.items():
                if count>=a.limit or attempts>=a.limit*5 or event_count>=a.per_event: break
                if len(g.get("P",[]))!=1 or len(g.get("S",[]))!=1: continue
                paired_stations+=1
                pp,ss=g["P"][0],g["S"][0]
                if not 0<ss.time-pp.time<24: continue
                t=UTCDateTime(ns=(pp.time.ns//10000000)*10000000)-5
                attempts+=1
                try:
                    st=retry(c.get_waveforms,net,sta,loc,"HN?",t-10,t+40)
                    inv=retry(c.get_stations,network=net,station=sta,location=loc,channel="HN?",starttime=t-10,endtime=t+40,level="response")
                except (FDSNNoDataException,*TRANSIENT) as exc:
                    print(f"Skipping {net}.{sta}.{loc}: {type(exc).__name__}",flush=True)
                    continue
                rows=[]; valid=True
                for axis in "ZNE":
                    traces=st.select(channel="HN"+axis)
                    if len(traces)!=1: valid=False; break
                    tr=traces[0].copy()
                    if tr.stats.sampling_rate!=100 or np.ma.isMaskedArray(tr.data): valid=False; break
                    orientation=inv.get_orientation(tr.id,t)
                    expected={"Z":(0,-90),"N":(0,0),"E":(90,0)}[axis]
                    if abs(orientation["dip"]-expected[1])>1 or (axis!="Z" and abs((orientation["azimuth"]-expected[0]+180)%360-180)>1): valid=False; break
                    if tr.stats.starttime>t-9 or tr.stats.endtime<t+39: valid=False; break
                    if (t.ns-tr.stats.starttime.ns)%10000000: valid=False; break
                    tr.remove_response(inventory=inv,output="ACC",pre_filt=(0.1,0.2,40,45),water_level=60)
                    tr.trim(t,t+30)
                    if tr.stats.npts!=3001 or tr.stats.starttime!=t or not np.isfinite(tr.data).all(): valid=False; break
                    rows.append(tr.data.astype(np.float32))
                if not valid: continue
                x=np.stack(rows)
                if not np.isfinite(x).all() or (x.std(axis=1)==0).any(): continue
                name=f"window-{count:04d}"
                st.write(str(a.output/(name+".mseed")),format="MSEED")
                inv.write(str(a.output/(name+".xml")),format="STATIONXML")
                path=a.output/(name+".npy")
                np.save(path,x,allow_pickle=False)
                record=dict(id=name,path=path.name,sha256=hashlib.sha256(path.read_bytes()).hexdigest(),
                    source=c.base_url,event_source=event_client.base_url,event_provider=a.event_provider,waveform_provider=waveform_provider,label_reference=str(ev.resource_id)+" "+str(pp.resource_id)+" "+str(ss.resource_id),
                    event_id=str(ev.resource_id),station=[net,sta,loc],start_utc=str(t),units="m/s^2",sample_rate_hz=100,component_order="ZNE",
                    p_sample=round((pp.time-t)*100),s_sample=round((ss.time-t)*100),
                    response_prefilter_hz=[0.1,0.2,40,45],response_water_level_db=60)
                manifest.write(json.dumps(record)+"\n"); manifest.flush(); count+=1; event_count+=1
            if count>=a.limit or attempts>=a.limit*5: break
    print(f"Events: {len(cat)}; manual picks: {manual_picks}; paired stations: {paired_stations}; attempts: {attempts}",flush=True)
    if not count: raise SystemExit("No qualifying authentic windows")
    print(f"Acquired {count} windows in {attempts} attempts")

if __name__=="__main__": main()
