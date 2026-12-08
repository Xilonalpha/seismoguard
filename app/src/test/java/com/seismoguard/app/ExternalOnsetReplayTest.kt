package com.seismoguard.app

import org.junit.Test
import org.junit.Assume.assumeTrue
import java.io.File

/** Opt-in evaluation of externally acquired, independently labeled acceleration CSVs.
 * Manifest TSV: id, source, label, reference_ns, filename, sha256 (tab separated).
 * No synthetic fallback. */
class ExternalOnsetReplayTest {
    @Test fun evaluateExternalDataset() {
        val path=System.getenv("SEISMOGUARD_REPLAY_MANIFEST")
        assumeTrue("No external dataset configured", !path.isNullOrBlank())
        val manifest=File(requireNotNull(path)).canonicalFile
        val root=requireNotNull(manifest.parentFile)
        val tolerance=System.getenv("SEISMOGUARD_REPLAY_TOLERANCE_NS")?.toLongOrNull()
            ?: error("Explicit matching tolerance required")
        require(tolerance>=0)
        val records=mutableListOf<OnsetEvaluation.Record>()
        val seenHashes=mutableSetOf<String>()
        manifest.useLines { lines ->
            val rows=lines.iterator()
            require(rows.hasNext() && rows.next()=="id\tsource\tlabel\treference_ns\tfilename\tsha256")
            while(rows.hasNext()) {
                val f=rows.next().split('\t')
                require(f.size==6)
                val file=File(root,f[4]).canonicalFile
                require(file.parentFile==root && file.isFile)
                require(file.length() in 1..52_000_000L)
                val bytes=file.readBytes()
                val hash=java.security.MessageDigest.getInstance("SHA-256").digest(bytes)
                    .joinToString("") { "%02x".format(it.toInt() and 255) }
                require(hash==f[5] && seenHashes.add(hash)) { "Checksum mismatch or duplicate waveform" }
                val label=OnsetReplay.Label.valueOf(f[2])
                val reference=if(f[3].isBlank()) null else f[3].toLong()
                val trace=bytes.inputStream().reader(Charsets.UTF_8).use { OnsetTraceImport.read(it,f[0],f[1],label,reference) }
                records.add(OnsetReplay.replay(trace).evaluation)
            }
        }
        require(records.isNotEmpty())
        val report=OnsetEvaluation.evaluate(records,tolerance)
        println("records=${records.size} tolerance_ns=$tolerance")
        println("positives=${report.positives} matched=${report.matched} missed=${report.missed}")
        println("recall=${report.recall} negative_hours=${report.negativeHours}")
        println("negative_detections=${report.negativeDetections} false_per_hour=${report.falseDetectionsPerHour}")
        println("unmatched=${report.unmatched} signed_delays_seconds=${report.delaysSeconds}")
    }
}
