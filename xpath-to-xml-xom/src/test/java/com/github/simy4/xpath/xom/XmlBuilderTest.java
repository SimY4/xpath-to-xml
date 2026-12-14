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
package com.github.simy4.xpath.xom;

import com.github.simy4.xpath.fixtures.AbstractXmlBuilderContractTest;
import nu.xom.Builder;
import nu.xom.Document;
import nu.xom.ParsingException;

import java.io.IOException;
import java.io.StringReader;

class XmlBuilderTest extends AbstractXmlBuilderContractTest<Document> {

  @Override
  protected boolean supportsEmptyDocument() {
    return false;
  }

  @Override
  protected Document parse(String xml) {
    try {
      return new Builder().build(new StringReader(xml));
    } catch (ParsingException | IOException e) {
      throw new IllegalArgumentException(e);
    }
  }

  @Override
  protected Document newDocument(String rootElement) {
    return parse(rootElement);
  }

  @Override
  protected String serialize(Document xml) {
    return xml.toXML();
  }
}
