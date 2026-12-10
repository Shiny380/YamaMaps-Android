package com.dmcdev.yama.record

import com.ctc.wstx.stax.WstxInputFactory
import com.ctc.wstx.stax.WstxOutputFactory
import io.jenetics.jpx.XMLProvider
import javax.xml.parsers.DocumentBuilderFactory
import javax.xml.stream.XMLInputFactory
import javax.xml.stream.XMLOutputFactory
import javax.xml.stream.XMLStreamConstants
import javax.xml.stream.XMLStreamException
import java.io.InputStream

class AndroidJpxXmlProvider : XMLProvider() {
    // JPX relies on StAX/DOM factories that are inconsistent across Android runtimes.
    // We pin Woodstox + namespace-aware DOM here so JPX read/write and extension DOM parsing remain stable.
    override fun xmlInputFactory(): XMLInputFactory = WstxInputFactory().apply {
        setProperty(XMLInputFactory.SUPPORT_DTD, false)
        setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false)
    }

    override fun xmlOutputFactory(): XMLOutputFactory = WstxOutputFactory()

    override fun documentBuilderFactory(): DocumentBuilderFactory =
        DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
            isExpandEntityReferences = false
        }
}

/** Validate the prolog before DOM parsing; Android DOM does not consistently support DTD flags. */
internal fun rejectGpxDoctype(input: InputStream) {
    val reader = AndroidJpxXmlProvider().xmlInputFactory().createXMLStreamReader(input)
    try {
        while (reader.hasNext()) {
            when (reader.next()) {
                XMLStreamConstants.DTD -> throw XMLStreamException("GPX must not contain a DTD")
                XMLStreamConstants.START_ELEMENT -> return
            }
        }
    } finally {
        reader.close()
    }
}
