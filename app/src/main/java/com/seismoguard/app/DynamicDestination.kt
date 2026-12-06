package com.seismoguard.app

object DynamicDestination {
    private const val PREFIX="station:"
    fun validId(id:String)=id.matches(Regex("[0-9a-f]{64}"))
    fun encode(id:String):String { require(validId(id));return PREFIX+id }
    fun id(target:String):String?=if(target.startsWith(PREFIX)) target.removePrefix(PREFIX).also{require(validId(it))} else null
    fun validate(target:String){if(id(target)==null)LanTransport.localAddress(target)}
}
