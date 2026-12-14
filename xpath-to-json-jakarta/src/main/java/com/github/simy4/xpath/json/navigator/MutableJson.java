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
package com.github.simy4.xpath.json.navigator;

import jakarta.json.JsonArray;
import jakarta.json.JsonArrayBuilder;
import jakarta.json.JsonObjectBuilder;
import jakarta.json.JsonString;
import jakarta.json.JsonValue;
import jakarta.json.spi.JsonProvider;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Mutable mirror of an immutable Jakarta JSON value.
 *
 * <p>Objects become {@link LinkedHashMap}s, arrays become {@link ArrayList}s and scalars stay the
 * original {@link JsonValue} instances.
 */
final class MutableJson {

  private MutableJson() {}

  static Object of(JsonValue json) {
    switch (json.getValueType()) {
      case OBJECT:
        final Map<String, Object> object = new LinkedHashMap<>();
        for (Map.Entry<String, JsonValue> entry : json.asJsonObject().entrySet()) {
          object.put(entry.getKey(), of(entry.getValue()));
        }
        return object;
      case ARRAY:
        final JsonArray array = json.asJsonArray();
        final List<Object> list = new ArrayList<>(array.size());
        for (JsonValue item : array) {
          list.add(of(item));
        }
        return list;
      default:
        return json;
    }
  }

  static JsonValue toJson(JsonProvider provider, Object value) {
    if (isObject(value)) {
      final JsonObjectBuilder builder = provider.createObjectBuilder();
      for (Map.Entry<String, Object> entry : object(value).entrySet()) {
        builder.add(entry.getKey(), toJson(provider, entry.getValue()));
      }
      return builder.build();
    }
    if (isArray(value)) {
      final JsonArrayBuilder builder = provider.createArrayBuilder();
      for (Object item : array(value)) {
        builder.add(toJson(provider, item));
      }
      return builder.build();
    }
    return (JsonValue) value;
  }

  static boolean isObject(Object value) {
    return value instanceof Map;
  }

  static boolean isArray(Object value) {
    return value instanceof List;
  }

  static boolean isNull(Object value) {
    return null == value
        || (value instanceof JsonValue
            && JsonValue.ValueType.NULL == ((JsonValue) value).getValueType());
  }

  static boolean isScalar(Object value) {
    return !isObject(value) && !isArray(value);
  }

  static boolean isEmptyContainer(Object value) {
    return (isObject(value) && object(value).isEmpty())
        || (isArray(value) && array(value).isEmpty());
  }

  @SuppressWarnings("unchecked")
  static Map<String, Object> object(Object value) {
    return (Map<String, Object>) value;
  }

  @SuppressWarnings("unchecked")
  static List<Object> array(Object value) {
    return (List<Object>) value;
  }

  static String text(Object scalar) {
    if (isNull(scalar)) {
      return "";
    }
    return scalar instanceof JsonString
        ? ((JsonString) scalar).getString()
        : String.valueOf(scalar);
  }

  static boolean isNumber(Object value) {
    return value instanceof JsonValue
        && JsonValue.ValueType.NUMBER == ((JsonValue) value).getValueType();
  }

  static boolean isBoolean(Object value) {
    return value instanceof JsonValue
        && (JsonValue.ValueType.TRUE == ((JsonValue) value).getValueType()
            || JsonValue.ValueType.FALSE == ((JsonValue) value).getValueType());
  }
}
