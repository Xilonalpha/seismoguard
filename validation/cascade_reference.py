import sys, subprocess, pathlib
import numpy as np
from obspy.core.inventory import Inventory, Network, Station, Channel, Response, InstrumentSensitivity, PolesZerosResponseStage
from obspy import UTCDateTime, read_inventory
# Controlled two-stage analog fixture, not an observed station.
stages=[]
for n, gain, units_in, units_out, pole in [(1,2.0,"M/S","V",1.0),(2,3.0,"V","COUNTS",4.0)]:
    p=-2*np.pi*pole
    norm=abs(2j*np.pi-p)
    stages.append(PolesZerosResponseStage(stage_sequence_number=n,stage_gain=gain,stage_gain_frequency=1.0,input_units=units_in,output_units=units_out,pz_transfer_function_type="LAPLACE (RADIANS/SECOND)",normalization_frequency=1.0,zeros=[],poles=[complex(p)],normalization_factor=norm))
response=Response(instrument_sensitivity=InstrumentSensitivity(6.0,1.0,"M/S","COUNTS"),response_stages=stages)
ch=Channel("BHZ","00",0,0,0,0,azimuth=0,dip=-90,sample_rate=64,response=response,start_date=UTCDateTime("2020-01-01"))
inv=Inventory([Network("XX",stations=[Station("TEST",0,0,0,channels=[ch])])],source="Synthetic numerical validation fixture")
path=pathlib.Path("cascade-reference.xml")
inv.write(str(path),format="STATIONXML",validate=True)
ref=read_inventory(str(path))[0][0][0].response
rows=np.loadtxt(subprocess.check_output(["java","-jar",sys.argv[1],str(path)],text=True).splitlines(),delimiter=",")
assert rows.shape==(256,3)
f=np.arange(1,257)/16
np.testing.assert_array_equal(rows[:,0],f)
h=ref.get_evalresp_response_for_frequencies(f,output="VEL")
np.testing.assert_allclose(rows[:,1]+1j*rows[:,2],h,rtol=1e-9,atol=1e-9)
print("256 complex StationXML cascade coefficients matched evalresp")
# Equivalent Hz representation of both stages, with different stage reference frequencies.
for stage, freq in zip(stages,[0.5,2.0]):
    stage.pz_transfer_function_type="LAPLACE (HERTZ)"
    stage.poles=[p/(2*np.pi) for p in stage.poles]
    stage.normalization_frequency=freq
    stage.stage_gain_frequency=freq
    stage.normalization_factor=abs(1j*freq-stage.poles[0])
response.instrument_sensitivity.value=float(abs(np.prod([s.stage_gain*s.normalization_factor/(1j-s.poles[0]) for s in stages])))
inv.write(str(path),format="STATIONXML",validate=True)
ref=read_inventory(str(path))[0][0][0].response
rows=np.loadtxt(subprocess.check_output(["java","-jar",sys.argv[1],str(path)],text=True).splitlines(),delimiter=",")
assert rows.shape==(256,3)
np.testing.assert_array_equal(rows[:,0],f)
h=ref.get_evalresp_response_for_frequencies(f,output="VEL")
np.testing.assert_allclose(rows[:,1]+1j*rows[:,2],h,rtol=1e-9,atol=1e-9)
print("256 additional Hz cascade coefficients matched evalresp")
