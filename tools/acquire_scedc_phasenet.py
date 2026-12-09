"""Selective historical international FDSN acquisition; no real-time polling.
Requires obspy, numpy. Only manually picked P/S and complete HNZ/HNN/HNE.
"""
import argparse, hashlib, json, time
from collections import Counter
from pathlib import Path
import numpy as np
from obspy import UTCDateTime
from obspy.core.event import Catalog
from obspy.geodetics import gps2dist_azimuth
import re
from obspy.clients.fdsn import Client, RoutingClient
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
    p.add_argument("--event-provider",choices=["SCEDC","NCEDC","USGS","GFZ","INGV","GEONET","RESIF","ETH","AUSPASS","NRCAN"],default="SCEDC")
    p.add_argument("--waveform-provider",choices=["SCEDC","NCEDC","EARTHSCOPE","GFZ","INGV","GEONET","RESIF","ETH","AUSPASS","NRCAN","NIEP","NOA","USP","EIDA_ROUTING","IRIS_FEDERATOR"],default=None)
    p.add_argument("--per-event",type=int,default=4)
    a=p.parse_args()
    if not 1<=a.per_event<=100: p.error("Invalid per-event limit")
    start,end=UTCDateTime(a.start),UTCDateTime(a.end)
    if not 0<end-start<=7*86400 or not 1<=a.limit<=100:
        p.error("Use at most seven days and 100 windows")
    a.output.mkdir(parents=True,exist_ok=False)
    endpoints={"NIEP":"https://eida-sc3.infp.ro","NOA":"https://eida.gein.noa.gr","USP":"https://seisrequest.iag.usp.br","AUSPASS":"https://auspass.edu.au","NRCAN":"https://earthquakescanada.nrcan.gc.ca","EARTHSCOPE":"https://service.earthscope.org"}
    event_client=Client(endpoints.get(a.event_provider,a.event_provider),timeout=30)
    waveform_provider=a.waveform_provider or ("EARTHSCOPE" if a.event_provider=="USGS" else a.event_provider)
    routing={"EIDA_ROUTING":"eida-routing","IRIS_FEDERATOR":"iris-federator"}
    c=RoutingClient(routing[waveform_provider],timeout=30) if waveform_provider in routing else Client(endpoints.get(waveform_provider,waveform_provider),timeout=30)
    recent_geonet=None
    capabilities=event_client.services.get("event",{})
    if "event" not in event_client.services:
        raise SystemExit("Selected catalog provider has no event service; choose a separate event provider")
    if waveform_provider not in routing and not {"station","dataselect"}.issubset(c.services):
        raise SystemExit("Selected waveform provider lacks station or dataselect service")
    cat=Catalog()
    summaries=Catalog()
    seen=set()
    diagnostics=Counter()
    associations={}
    regional_clients={}
    def regional_match(event,event_id):
        origin=event.preferred_origin()
        if origin is None or origin.time is None: return None
        match=re.fullmatch(r"(ci|nc)([0-9]+)",event_id)
        providers=[{"ci":"SCEDC","nc":"NCEDC"}[match[1]]] if match else ["GFZ","INGV","GEONET","SCEDC","NCEDC","RESIF","ETH","AUSPASS","NRCAN"]
        accepted=[]
        for provider in providers:
            try:
                if provider not in regional_clients:
                    regional_clients[provider]=Client(endpoints.get(provider,provider),timeout=30)
                if "event" not in regional_clients[provider].services:
                    diagnostics["regional_no_event_service"]+=1
                    continue
                client=regional_clients[provider]
                caps=client.services.get("event",{})
                if match:
                    options={"eventid":match[2]}
                else:
                    options=dict(starttime=origin.time-5,endtime=origin.time+5)
                if "includearrivals" in caps and (match or provider not in ("INGV","GEONET")):
                    options["includearrivals"]=True
                candidates=retry(client.get_events,**options)
                nearby=[]
                for candidate in candidates:
                    other=candidate.preferred_origin()
                    if other is None or other.time is None: continue
                    dt=abs(other.time-origin.time)
                    km=gps2dist_azimuth(origin.latitude,origin.longitude,other.latitude,other.longitude)[0]/1000
                    if np.isfinite(km) and dt<=5 and km<=20:
                        nearby.append((candidate,dt,km))
                if len(nearby)!=1:
                    diagnostics["regional_ambiguous_or_missing"]+=1
                    continue
                candidate,dt,km=nearby[0]
                if not candidate.picks or not candidate.preferred_origin().arrivals:
                    resource=str(candidate.resource_id)
                    from urllib.parse import urlparse, parse_qs
                    rid=parse_qs(urlparse(resource).query).get("eventid",[resource.rstrip("/").rsplit("/",1)[-1]])[0]
                    opts={"eventid":rid}
                    if "includearrivals" in caps: opts["includearrivals"]=True
                    detail=retry(client.get_events,**opts)
                    if len(detail)!=1 or str(detail[0].resource_id)!=resource: continue
                    candidate=detail[0]
                    other=candidate.preferred_origin()
                    if other is None or other.time is None: continue
                    dt=abs(other.time-origin.time)
                    km=gps2dist_azimuth(origin.latitude,origin.longitude,other.latitude,other.longitude)[0]/1000
                    if not np.isfinite(km) or dt>5 or km>20: continue
                if not candidate.picks or not candidate.preferred_origin().arrivals: continue
                accepted.append((candidate,dict(global_event_id=str(event.resource_id),regional_event_id=str(candidate.resource_id),provider=provider,source=client.base_url,origin_difference_s=dt,distance_km=km,method="regional_id" if match else "unique_spatiotemporal_candidate")))
            except (FDSNException,ValueError,TypeError) as exc:
                diagnostics["regional_"+provider+"_"+type(exc).__name__]+=1
        if not accepted: return None
        # Prefer explicit IDs; otherwise retain only unambiguous cross-provider candidates.
        if len(accepted)!=1:
            diagnostics["multiple_regional_candidates"]+=1
            return None
        candidate,association=accepted[0]
        associations[str(candidate.resource_id)]=association
        diagnostics["regional_match"]+=1
        return candidate
    cursor=start
    while cursor<end:
        query=dict(starttime=cursor,endtime=min(cursor+86400,end),minmagnitude=3)
        if "limit" in capabilities: query["limit"]=20
        if a.event_provider=="SCEDC" and "includearrivals" in capabilities:
            query["includearrivals"]=True
        cursor=query["endtime"]
        try:
            daily=retry(event_client.get_events,**query)
        except FDSNNoDataException:
            diagnostics["empty_days"]+=1
            continue
        for event in daily[:20]:
            resource=str(event.resource_id)
            if resource in seen: continue
            seen.add(resource)
            summaries.append(event)
            if event.picks and event.preferred_origin() and event.preferred_origin().arrivals:
                cat.append(event)
                continue
            event_id=resource.rstrip("/").rsplit("/",1)[-1]
            if "eventid=" in resource:
                from urllib.parse import urlparse, parse_qs
                event_id=parse_qs(urlparse(resource).query).get("eventid",[event_id])[0]
            if a.event_provider=="USGS":
                regional=regional_match(event,event_id)
                if regional is not None:
                    cat.append(regional)
                    continue
            options={"eventid":event_id}
            if a.event_provider!="USGS" and "includearrivals" in capabilities:
                options["includearrivals"]=True
            try:
                detail=retry(event_client.get_events,**options)
                if len(detail)==1: cat.append(detail[0])
                else: diagnostics["ambiguous_detail"]+=1
            except FDSNException as exc:
                diagnostics["detail_"+type(exc).__name__]+=1
                print(f"Event detail unavailable {event_id}: {type(exc).__name__}",flush=True)
    (a.output/"associations.json").write_text(json.dumps(associations,indent=2,allow_nan=False))
    summaries.write(str(a.output/"catalog.xml"),format="QUAKEML")
    print(f"Catalog summaries: {len(summaries)}; detailed events: {len(cat)}",flush=True)
    cat.write(str(a.output/"events.xml"),format="QUAKEML")
    count=0; attempts=0; manual_picks=0; paired_stations=0
    with (a.output/"manifest.jsonl").open("x") as manifest:
        for ev in cat:
            event_count=0
            association=associations.get(str(ev.resource_id))
            active_client=regional_clients[association["provider"]] if association and not a.waveform_provider else c
            origin=ev.preferred_origin()
            if origin is None or ev.event_type!="earthquake":
                diagnostics["missing_origin_or_earthquake_type"]+=1
                continue
            picks={str(x.resource_id):x for x in ev.picks}
            groups={}
            for arrival in origin.arrivals:
                pick=picks.get(str(arrival.pick_id))
                if pick is None:
                    diagnostics["missing_pick"]+=1; continue
                if pick.evaluation_mode!="manual":
                    diagnostics["nonmanual_or_unspecified_pick"]+=1; continue
                if arrival.phase not in ("P","S"):
                    diagnostics["other_phase"]+=1; continue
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
                selected_client=active_client
                selected_provider=association["provider"] if association and not a.waveform_provider else waveform_provider
                if selected_provider=="GEONET" and UTCDateTime()-t<7*86400:
                    if recent_geonet is None:
                        recent_geonet=Client("https://service-nrt.geonet.org.nz",timeout=30)
                    selected_client=recent_geonet
                primary_client=selected_client
                primary_provider=selected_provider
                options=[primary_provider]
                if not a.waveform_provider:
                    options.extend(p for p in ("EIDA_ROUTING","IRIS_FEDERATOR") if p!=primary_provider)
                acquired=False
                for selected_provider in options:
                    try:
                        selected_client=primary_client if selected_provider==primary_provider else RoutingClient(routing[selected_provider],timeout=30)
                        inv=retry(selected_client.get_stations,network=net,station=sta,location=loc or "--",channel="HN?",starttime=t-10,endtime=t+40,level="response")
                        channels={ch.code for network in inv for station in network for ch in station
                                  if network.code==net and station.code==sta and ch.location_code==loc and ch.sample_rate==100}
                        if not {"HNZ","HNN","HNE"}.issubset(channels):
                            diagnostics["missing_pick_location_acceleration_triplet"]+=1
                            continue
                        st=retry(selected_client.get_waveforms,network=net,station=sta,location=loc or "--",channel="HN?",starttime=t-10,endtime=t+40)
                        if not st: continue
                        acquired=True
                        diagnostics["acquired_from_"+selected_provider]+=1
                        break
                    except FDSNException as exc:
                        diagnostics["station_"+selected_provider+"_"+type(exc).__name__]+=1
                        print(f"Skipping {selected_provider} {net}.{sta}.{loc}: {type(exc).__name__}",flush=True)
                if not acquired: continue
                rows=[]; valid=True
                for axis in "ZNE":
                    traces=st.select(channel="HN"+axis)
                    if len(traces)!=1: valid=False; break
                    tr=traces[0].copy()
                    if tr.stats.sampling_rate!=100 or np.ma.isMaskedArray(tr.data): valid=False; break
                    try:
                        orientation=inv.get_orientation(tr.id,t)
                    except (ValueError,LookupError) as exc:
                        diagnostics["orientation_unavailable"]+=1
                        valid=False; break
                    expected={"Z":(0,-90),"N":(0,0),"E":(90,0)}[axis]
                    if abs(orientation["dip"]-expected[1])>1 or (axis!="Z" and abs((orientation["azimuth"]-expected[0]+180)%360-180)>1): valid=False; break
                    if tr.stats.starttime>t-9 or tr.stats.endtime<t+39: valid=False; break
                    if (t.ns-tr.stats.starttime.ns)%10000000: valid=False; break
                    try:
                        tr.remove_response(inventory=inv,output="ACC",pre_filt=(0.1,0.2,40,45),water_level=60)
                    except (ValueError,LookupError) as exc:
                        diagnostics["response_unavailable"]+=1
                        valid=False; break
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
                    raw_waveform_sha256=hashlib.sha256((a.output/(name+".mseed")).read_bytes()).hexdigest(),stationxml_sha256=hashlib.sha256((a.output/(name+".xml")).read_bytes()).hexdigest(),
                    source=("routing:"+routing[selected_provider] if selected_provider in routing else selected_client.base_url),event_source=association["source"] if association else event_client.base_url,event_provider=association["provider"] if association else a.event_provider,waveform_provider=selected_provider,catalog_provider=a.event_provider,association=association,label_reference=str(ev.resource_id)+" "+str(pp.resource_id)+" "+str(ss.resource_id),
                    event_id=str(ev.resource_id),station=[net,sta,loc],start_utc=str(t),units="m/s^2",sample_rate_hz=100,component_order="ZNE",
                    p_sample=round((pp.time-t)*100),s_sample=round((ss.time-t)*100),
                    response_prefilter_hz=[0.1,0.2,40,45],response_water_level_db=60)
                manifest.write(json.dumps(record)+"\n"); manifest.flush(); count+=1; event_count+=1
            if count>=a.limit or attempts>=a.limit*5: break
    print(f"Events: {len(cat)}; manual picks: {manual_picks}; paired stations: {paired_stations}; attempts: {attempts}",flush=True)
    status="evaluatable" if count else ("detail_unavailable" if not len(cat) and len(summaries) else "no_eligible_windows")
    (a.output/"acquisition-status.json").write_text(json.dumps(dict(status=status,catalog_events=len(summaries),detailed_events=len(cat),manual_picks=manual_picks,paired_stations=paired_stations,attempts=attempts,windows=count,diagnostics=dict(diagnostics)),indent=2))
    if not count: raise SystemExit("No qualifying authentic windows")
    print(f"Acquired {count} windows in {attempts} attempts")

if __name__=="__main__": main()
