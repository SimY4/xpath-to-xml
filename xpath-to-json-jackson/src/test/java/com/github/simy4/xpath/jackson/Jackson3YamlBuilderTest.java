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

import com.github.simy4.xpath.fixtures.AbstractJsonBuilderContractTest;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.JsonNodeFactory;
import tools.jackson.dataformat.yaml.YAMLMapper;
import tools.jackson.dataformat.yaml.YAMLWriteFeature;

class Jackson3YamlBuilderTest extends AbstractJsonBuilderContractTest<JsonNode> {

  private final YAMLMapper yamlMapper =
      YAMLMapper.builder()
          .disable(YAMLWriteFeature.WRITE_DOC_START_MARKER, YAMLWriteFeature.SPLIT_LINES)
          .build();

  @Override
  protected String fixtureType() {
    return "yaml";
  }

  @Override
  protected JsonNode parse(String document) {
    return yamlMapper.readTree(document);
  }

  @Override
  protected JsonNode newObject() {
    return JsonNodeFactory.instance.objectNode();
  }

  @Override
  protected String render(JsonNode json) {
    return yamlMapper.writeValueAsString(json);
  }
}
