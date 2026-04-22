package com.example.mapapp.record

import com.ctc.wstx.stax.WstxInputFactory
import com.ctc.wstx.stax.WstxOutputFactory
import io.jenetics.jpx.XMLProvider
import javax.xml.parsers.DocumentBuilderFactory
import javax.xml.stream.XMLInputFactory
import javax.xml.stream.XMLOutputFactory

class AndroidJpxXmlProvider : XMLProvider() {
    override fun xmlInputFactory(): XMLInputFactory = WstxInputFactory()

    override fun xmlOutputFactory(): XMLOutputFactory = WstxOutputFactory()

    override fun documentBuilderFactory(): DocumentBuilderFactory =
        DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
        }
}
