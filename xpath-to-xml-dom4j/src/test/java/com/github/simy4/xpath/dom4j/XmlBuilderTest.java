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
package com.github.simy4.xpath.dom4j;

import com.github.simy4.xpath.fixtures.AbstractXmlBuilderContractTest;
import org.dom4j.Document;
import org.dom4j.DocumentException;
import org.dom4j.DocumentHelper;

class XmlBuilderTest extends AbstractXmlBuilderContractTest<Document> {

  @Override
  protected Document parse(String xml) {
    try {
      return DocumentHelper.parseText(xml);
    } catch (DocumentException de) {
      throw new IllegalArgumentException(de);
    }
  }

  @Override
  protected Document newDocument(String rootElement) {
    return DocumentHelper.createDocument();
  }

  @Override
  protected String serialize(Document xml) {
    return xml.asXML();
  }
}
