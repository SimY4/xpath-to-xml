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
import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONTokener;

import java.util.Objects;

class XmlBuilderTest extends AbstractJsonBuilderContractTest<Object> {

  @Override
  protected String fixtureType() {
    return "json";
  }

  @Override
  protected Object parse(String document) {
    return new JSONTokener(document).nextValue();
  }

  @Override
  protected Object newObject() {
    return new JSONObject();
  }

  @Override
  protected String render(Object json) {
    if (json instanceof JSONObject) {
      return ((JSONObject) json).toString(2);
    } else if (json instanceof JSONArray) {
      return ((JSONArray) json).toString(2);
    }
    return String.valueOf(json);
  }

  @Override
  protected boolean jsonEquals(Object actual, Object expected) {
    if (actual instanceof JSONObject) {
      return ((JSONObject) actual).similar(expected);
    } else if (actual instanceof JSONArray) {
      return ((JSONArray) actual).similar(expected);
    }
    return Objects.equals(actual, expected);
  }
}
