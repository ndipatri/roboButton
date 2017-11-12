package com.ndipatri.iot.roboButton.models


data class RoboButtonAttachment(var description: String = defaultDescription, var distanceThreshold: Int = 5, var placeId: String? = null) {

    val attachment: Array<String?>
        get() = arrayOf(description, distanceThreshold.toString(), placeId)

    constructor(attachmentContents: Array<String>): this() {
        this.description = attachmentContents[0]
        this.distanceThreshold = Integer.parseInt(attachmentContents[1])
        this.placeId = attachmentContents[2]
    }

    constructor(eddystoneBeacon: EddystoneBeacon): this() {
        this.description = eddystoneBeacon.description ?: defaultDescription
        this.distanceThreshold = eddystoneBeacon.distanceThreshold
        this.placeId = eddystoneBeacon.placeId
    }

    companion object {
        val defaultDescription = "a new beacon"
    }
}
