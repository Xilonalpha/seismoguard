package com.seismoguard.app
import java.io.OutputStream
import java.util.zip.ZipOutputStream
import java.util.zip.ZipEntry
object ComparisonArchive {
    fun write(output:OutputStream,window:ComparisonCapture.Window,rows:List<ProfessionalCalibration.Result>,reports:List<ComparisonPipeline.Report?>){
        require(reports.size<=rows.size)
        ZipOutputStream(output).use{zip->
            fun entry(name:String,body:(Appendable)->Unit){
                zip.putNextEntry(ZipEntry(name))
                val writer=zip.writer(Charsets.UTF_8)
                body(writer);writer.flush();zip.closeEntry()
            }
            entry("README.txt"){w->
                w.append("EXPERIMENTAL; correlation does not confirm an earthquake. Absolute UTC uncertainty unknown.\n")
                w.append("Station data are decoded counts and reconstructed values, not original MiniSEED or StationXML bytes.\n")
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
