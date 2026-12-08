package com.seismoguard.app
import java.io.OutputStream
import java.util.zip.ZipOutputStream
import java.util.zip.ZipEntry
object ComparisonArchive {
    fun write(output:OutputStream,window:ComparisonCapture.Window,rows:List<ProfessionalCalibration.Result>,reports:List<ComparisonPipeline.Report?>,provenance:ProfessionalCalibration.Provenance?=null){
        require(reports.size<=rows.size)
        ZipOutputStream(output).use{zip->
            fun entry(name:String,body:(Appendable)->Unit){
                zip.putNextEntry(ZipEntry(name))
                val writer=zip.writer(Charsets.UTF_8)
                body(writer);writer.flush();zip.closeEntry()
            }
            if(provenance!=null){
                for((name,bytes) in listOf("station.mseed" to provenance.waveform,"station.xml" to provenance.stationXml)){
                    zip.putNextEntry(ZipEntry(name));zip.write(bytes);zip.closeEntry()
                }
                entry("SHA256SUMS"){w->w.append(ArchiveDigest.sha256(provenance.waveform)+"  station.mseed\n"+ArchiveDigest.sha256(provenance.stationXml)+"  station.xml\n")}
                entry("sources.txt"){w->w.append(provenance.waveformUrl+"\n"+provenance.stationUrl+"\n")}
            }
            entry("README.txt"){w->
                w.append("EXPERIMENTAL; correlation does not confirm an earthquake. Absolute UTC uncertainty unknown.\n")
                w.append(if(provenance==null)"Original station files unavailable.\n" else "Original station files included; SHA256SUMS covers these two files only.\n")
                w.append("Phone timestamps are monotonic nanoseconds. Clock anchor: ${window.anchor.elapsedNs},${window.anchor.utcMs},${window.anchor.readSpanNs}\n")
                w.append("Rotation: ${window.rotation?.joinToString(",") ?: "UNKNOWN"}\n")
                w.append("Bias: ${window.calibration?.bias?.joinToString(",") ?: "UNKNOWN"}\n")
                w.append("Gain: ${window.calibration?.gain?.joinToString(",") ?: "UNKNOWN"}\n")
            }
            entry("phone.csv"){w->
                w.append("elapsed_ns,x_m_s2,y_m_s2,z_m_s2\n")
                for(s in window.samples)w.append("${s.nanos},${s.x},${s.y},${s.z}\n")
            }
            entry("station.csv"){CalibrationCsv.write(rows,it)}
            entry("comparison.txt"){w->
                rows.forEachIndexed{i,row->
                    w.append("Segment ${i+1}: ${row.raw.source} ${row.raw.start}\n")
                    w.append(if(i>=reports.size)"NOT_ANALYZED" else reports[i]?.let{ComparisonReport.format(it)} ?: "UNAVAILABLE")
                    w.append("\n\n")
                }
            }
        }
    }
}
