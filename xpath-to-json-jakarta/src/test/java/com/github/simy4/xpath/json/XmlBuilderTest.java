/*
 * Copyright 2018-2026 Alex Simkin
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
package com.github.simy4.xpath.json;

import com.github.simy4.xpath.fixtures.AbstractJsonBuilderContractTest;
import jakarta.json.Json;
import jakarta.json.JsonValue;
import jakarta.json.stream.JsonGenerator;

import java.io.StringReader;
import java.io.StringWriter;
import java.util.Map;

class XmlBuilderTest extends AbstractJsonBuilderContractTest<JsonValue> {

  @Override
  protected String fixtureType() {
    return "json";
  }

  @Override
  protected JsonValue parse(String document) {
    try (var reader = Json.createReader(new StringReader(document))) {
      return reader.readValue();
    }
  }

  @Override
  protected JsonValue newObject() {
    return JsonValue.EMPTY_JSON_OBJECT;
  }

  @Override
  protected String render(JsonValue json) {
    var out = new StringWriter();
    try (var writer =
        Json.createWriterFactory(Map.of(JsonGenerator.PRETTY_PRINTING, true)).createWriter(out)) {
      writer.write(json);
    }
    return out.toString();
  }
}
