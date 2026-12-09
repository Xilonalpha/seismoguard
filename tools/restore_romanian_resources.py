"""Restore explicitly reviewed Romanian-default resource files, without overwriting locale entries."""
from pathlib import Path
import xml.etree.ElementTree as ET
from copy import deepcopy
root=Path("app/src/main/res")
files=["strings.xml","sg_calibration_text.xml","sg_cal_auto.xml","sg_calibration_prof.xml","sg_cal_export.xml","sg_cal_retry_face.xml","sg_ui_strings.xml","sg_capture.xml","sg_charts.xml","sg_compare.xml","sg_dynamic.xml","sg_energy.xml","sg_engine_text.xml","sg_feedback.xml","sg_filtered.xml","sg_gravity_model.xml","sg_history.xml","sg_psd_history.xml","sg_input_text.xml","sg_live_text.xml","sg_location_report.xml","sg_map_filters.xml","sg_map_attribution.xml","sg_map.xml","sg_map_legend.xml","sg_navigation.xml","sg_phase_status.xml","sg_prof_channels.xml","sg_prof_discovery.xml","sg_prof.xml","sg_psd.xml","sg_credentials.xml","sg_service_text.xml","sg_station_groups.xml","sg_stats.xml","sg_wave_timing.xml","sg_welch.xml"]
target=root/"values-ro"
target.mkdir(exist_ok=True)
existing={e.get("name") for p in target.glob("*.xml") for e in ET.parse(p).getroot()}
out=ET.Element("resources")
for name in files:
    for e in ET.parse(root/"values"/name).getroot():
        key=e.get("name")
        if e.tag=="string" and key and key not in existing and e.get("translatable")!="false":
            out.append(deepcopy(e))
            existing.add(key)
if len(out):
    path=target/"sg_restored_romanian.xml"
    if path.exists():
        old=ET.parse(path).getroot()
        old.extend(out)
        out=old
    ET.indent(out)
    ET.ElementTree(out).write(path,encoding="utf-8",xml_declaration=True)
print("Romanian resources in restoration file:",len(out))
