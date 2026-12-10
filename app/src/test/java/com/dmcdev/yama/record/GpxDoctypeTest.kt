package com.dmcdev.yama.record

import org.junit.Test
import javax.xml.stream.XMLStreamException

class GpxDoctypeTest {
    @Test fun normalGpxIsAccepted() {
        "<gpx version=\"1.1\"><trk/></gpx>".byteInputStream().use(::rejectGpxDoctype)
    }

    @Test(expected = XMLStreamException::class)
    fun dtdIsRejected() {
        "<!DOCTYPE gpx [<!ENTITY test 'value'>]><gpx/>".byteInputStream().use(::rejectGpxDoctype)
    }
}
