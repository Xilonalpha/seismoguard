package com.seismoguard.app
object MiniSeedReader {
    fun parse(bytes:ByteArray):List<MiniSeed3.Record>{
        require(bytes.size>=3)
        return if(bytes[0]==77.toByte() && bytes[1]==83.toByte() && bytes[2]==3.toByte())MiniSeed3.parse(bytes) else MiniSeed2.parse(bytes)
    }
}
