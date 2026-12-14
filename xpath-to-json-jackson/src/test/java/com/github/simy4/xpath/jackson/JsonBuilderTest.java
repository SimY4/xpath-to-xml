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
package com.github.simy4.xpath.jackson;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.github.simy4.xpath.fixtures.AbstractJsonBuilderContractTest;

import java.io.UncheckedIOException;

class JsonBuilderTest extends AbstractJsonBuilderContractTest<JsonNode> {

  private final JsonMapper jsonMapper = new JsonMapper();

  @Override
  protected String fixtureType() {
    return "json";
  }

  @Override
  protected JsonNode parse(String document) {
    try {
      return jsonMapper.readTree(document);
    } catch (JsonProcessingException e) {
      throw new UncheckedIOException(e);
    }
  }

  @Override
  protected JsonNode newObject() {
    return JsonNodeFactory.instance.objectNode();
  }

  @Override
  protected String render(JsonNode json) {
    try {
      return jsonMapper.writer(SerializationFeature.INDENT_OUTPUT).writeValueAsString(json);
    } catch (JsonProcessingException e) {
      throw new UncheckedIOException(e);
    }
  }
}
