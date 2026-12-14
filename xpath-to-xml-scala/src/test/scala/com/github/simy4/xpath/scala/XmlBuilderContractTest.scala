/*
 * Copyright 2026 Alex Simkin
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
package com.github.simy4.xpath
package scala

import fixtures.AbstractXmlBuilderContractTest
import xml.{ Elem, XML }

class XmlBuilderContractTest extends AbstractXmlBuilderContractTest[Elem] {
  override protected def supportsEmptyDocument(): Boolean       = false
  override protected def parse(xml: String): Elem               = XML.loadString(xml)
  override protected def newDocument(rootElement: String): Elem = parse(rootElement)
  override protected def serialize(xml: Elem): String           = xml.toString
}
