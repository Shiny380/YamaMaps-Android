package com.example.mapapp.record

import com.ctc.wstx.stax.WstxInputFactory
import com.ctc.wstx.stax.WstxOutputFactory
import io.jenetics.jpx.XMLProvider
import javax.xml.parsers.DocumentBuilderFactory
import javax.xml.stream.XMLInputFactory
import javax.xml.stream.XMLOutputFactory

class AndroidJpxXmlProvider : XMLProvider() {
    // JPX relies on StAX/DOM factories that are inconsistent across Android runtimes.
    // We pin Woodstox + namespace-aware DOM here so JPX read/write and extension DOM parsing remain stable.
    override fun xmlInputFactory(): XMLInputFactory = WstxInputFactory()

    override fun xmlOutputFactory(): XMLOutputFactory = WstxOutputFactory()

    override fun documentBuilderFactory(): DocumentBuilderFactory =
        DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
        }
}
