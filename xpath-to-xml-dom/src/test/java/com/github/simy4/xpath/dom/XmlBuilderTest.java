/*
 * Copyright 2017-2026 Alex Simkin
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.github.simy4.xpath.dom;

import com.github.simy4.xpath.fixtures.AbstractXmlBuilderContractTest;
import org.w3c.dom.Document;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;

import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.TransformerException;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;

import java.io.IOException;
import java.io.StringReader;
import java.io.StringWriter;

class XmlBuilderTest extends AbstractXmlBuilderContractTest<Document> {

  private final DocumentBuilderFactory documentBuilderFactory = documentBuilderFactory();

  /**
   * Factory of parsed and created documents.
   *
   * @return document builder factory
   */
  DocumentBuilderFactory documentBuilderFactory() {
    return DocumentBuilderFactory.newInstance();
  }

  @Override
  protected boolean namespaceAware() {
    return documentBuilderFactory.isNamespaceAware();
  }

  @Override
  protected Document parse(String xml) {
    try {
      return documentBuilderFactory
          .newDocumentBuilder()
          .parse(new InputSource(new StringReader(xml)));
    } catch (ParserConfigurationException | SAXException | IOException e) {
      throw new IllegalArgumentException(e);
    }
  }

  @Override
  protected Document newDocument(String rootElement) {
    try {
      return documentBuilderFactory.newDocumentBuilder().newDocument();
    } catch (ParserConfigurationException pce) {
      throw new IllegalStateException(pce);
    }
  }

  @Override
  protected String serialize(Document xml) {
    try {
      var transformer = TransformerFactory.newInstance().newTransformer();
      transformer.setOutputProperty(OutputKeys.OMIT_XML_DECLARATION, "yes");
      var out = new StringWriter();
      transformer.transform(new DOMSource(xml), new StreamResult(out));
      return out.toString();
    } catch (TransformerException te) {
      throw new IllegalStateException(te);
    }
  }
}
