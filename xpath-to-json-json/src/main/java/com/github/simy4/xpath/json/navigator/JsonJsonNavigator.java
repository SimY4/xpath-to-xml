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
package com.github.simy4.xpath.json.navigator;

import com.github.simy4.xpath.XmlBuilderException;
import com.github.simy4.xpath.navigator.Navigator;
import org.json.JSONArray;
import org.json.JSONObject;

import javax.xml.XMLConstants;
import javax.xml.namespace.QName;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Pattern;

/**
 * org.json model navigator.
 *
 * <p>Maps JSON onto the XPath data model as natural JSON: an object key is a child element, an
 * array under a key holds repeated sibling elements of that name, keys with scalar values are also
 * attributes, and items of arrays not stored under a key are anonymous elements. {@link JSONObject}
 * keys are unordered, so the relative order of different keys is unspecified.
 *
 * @author Alex Simkin
 * @since 1.0
 */
public class JsonJsonNavigator implements Navigator<JsonJsonNode> {

  private static final Pattern JSON_NUMBER =
      Pattern.compile("-?(?:0|[1-9]\\d*)(?:\\.\\d+)?(?:[eE][+-]?\\d+)?");

  private final JsonJsonNode json;

  public JsonJsonNavigator(JsonJsonNode json) {
    this.json = json;
  }

  @Override
  public JsonJsonNode root() {
    return json;
  }

  @Override
  public JsonJsonNode parentOf(JsonJsonNode node) {
    return node.getParent();
  }

  @Override
  public Iterable<? extends JsonJsonNode> elementsOf(JsonJsonNode parent) {
    final Object value = parent.get();
    final List<JsonJsonNode> children = new ArrayList<>();
    if (value instanceof JSONObject) {
      final JSONObject object = (JSONObject) value;
      for (String key : new ArrayList<>(object.keySet())) {
        final Object child = object.opt(key);
        if (child instanceof JSONArray) {
          final JSONArray items = (JSONArray) child;
          for (int i = 0; i < items.length(); i++) {
            children.add(JsonJsonNode.keyed(parent, key, i, items.opt(i), false));
          }
        } else {
          children.add(JsonJsonNode.keyed(parent, key, -1, child, false));
        }
      }
    } else if (value instanceof JSONArray) {
      final JSONArray items = (JSONArray) value;
      for (int i = 0; i < items.length(); i++) {
        children.add(JsonJsonNode.anonymous(parent, i, items.opt(i)));
      }
    }
    return children;
  }

  @Override
  public Iterable<? extends JsonJsonNode> attributesOf(JsonJsonNode parent) {
    final Object value = parent.get();
    if (!(value instanceof JSONObject)) {
      return Collections.emptyList();
    }
    final JSONObject object = (JSONObject) value;
    final List<JsonJsonNode> attributes = new ArrayList<>();
    for (String key : new ArrayList<>(object.keySet())) {
      final Object child = object.opt(key);
      if (isScalar(child)) {
        attributes.add(JsonJsonNode.keyed(parent, key, -1, child, true));
      }
    }
    return attributes;
  }

  @Override
  public JsonJsonNode createAttribute(JsonJsonNode parent, QName attribute)
      throws XmlBuilderException {
    checkName(attribute);
    if (JsonJsonNode.ANONYMOUS.equals(attribute)) {
      throw new XmlBuilderException("Unable to create anonymous attribute");
    }
    return JsonJsonNode.detachedKeyed(parent, attribute.getLocalPart(), "", true);
  }

  @Override
  public JsonJsonNode createElement(JsonJsonNode parent, QName element) throws XmlBuilderException {
    checkName(element);
    return JsonJsonNode.ANONYMOUS.equals(element)
        ? JsonJsonNode.detachedAnonymous(parent, new JSONObject())
        : JsonJsonNode.detachedKeyed(parent, element.getLocalPart(), new JSONObject(), false);
  }

  @Override
  public void setText(JsonJsonNode node, String text) throws XmlBuilderException {
    if (node.isRoot()) {
      throw new XmlBuilderException("Unable to set text to JSON document root");
    }
    final Object current = node.get();
    final Object replacement;
    if (JSONObject.NULL.equals(current) || isEmptyContainer(current)) {
      replacement = text;
    } else if (isScalar(current)) {
      replacement = typed(current, text);
    } else {
      throw new XmlBuilderException(
          "Unable to set text to non-empty JSON "
              + (current instanceof JSONObject ? "object" : "array")
              + ": "
              + node);
    }
    replace(node, replacement);
  }

  @Override
  public void appendChild(JsonJsonNode parent, JsonJsonNode node) throws XmlBuilderException {
    checkDetached(node);
    if (node.isAnonymous()) {
      throw new XmlBuilderException("Unable to append anonymous JSON element to " + parent);
    }
    Object parentValue = parent.get();
    if (JSONObject.NULL.equals(parentValue)) {
      if (parent.isRoot()) {
        throw new XmlBuilderException("Unable to append child to null JSON document");
      }
      replace(parent, new JSONObject());
      parentValue = parent.get();
    }
    if (!(parentValue instanceof JSONObject)) {
      throw new XmlBuilderException(
          "Unable to append " + node.getKey() + " to non-object JSON: " + parent);
    }
    final JSONObject object = (JSONObject) parentValue;
    final String key = node.getKey();
    final Object existing = object.opt(key);
    if (null == existing) {
      object.put(key, node.value());
      node.attach(parent, -1);
    } else if (node.isAttribute()) {
      throw new XmlBuilderException(
          "Unable to create attribute " + key + ": key already holds " + existing);
    } else if (existing instanceof JSONArray) {
      final JSONArray items = (JSONArray) existing;
      items.put(node.value());
      node.attach(parent, items.length() - 1);
    } else {
      final JSONArray items = new JSONArray();
      items.put(existing);
      items.put(node.value());
      object.put(key, items);
      node.attach(parent, 1);
    }
  }

  @Override
  public void appendNext(JsonJsonNode node, JsonJsonNode append) throws XmlBuilderException {
    insertSibling(node, append, true);
  }

  @Override
  public void appendPrev(JsonJsonNode node, JsonJsonNode prepend) throws XmlBuilderException {
    insertSibling(node, prepend, false);
  }

  @Override
  public void remove(JsonJsonNode node) throws XmlBuilderException {
    if (node.isRoot()) {
      throw new XmlBuilderException("Unable to remove JSON document root");
    }
    if (!node.isAttached()) {
      throw new XmlBuilderException("Unable to remove detached JSON node " + node);
    }
    // removal below locates the value by node index hint and identity, not via the removed flag
    node.markRemoved();
    final Object parentValue = node.getParent().get();
    if (node.isKeyed()) {
      if (!(parentValue instanceof JSONObject)) {
        return;
      }
      final JSONObject object = (JSONObject) parentValue;
      final Object existing = object.opt(node.getKey());
      if (existing instanceof JSONArray) {
        removeFrom((JSONArray) existing, node);
      } else if (null != existing) {
        object.remove(node.getKey());
      }
    } else if (parentValue instanceof JSONArray) {
      removeFrom((JSONArray) parentValue, node);
    }
  }

  private void insertSibling(JsonJsonNode node, JsonJsonNode sibling, boolean after)
      throws XmlBuilderException {
    checkDetached(sibling);
    if (node.isRoot() || !node.isAttached()) {
      throw new XmlBuilderException("Unable to insert sibling of " + node);
    }
    final JsonJsonNode parent = node.getParent();
    if (node.isAnonymous() != sibling.isAnonymous()) {
      // anonymous items and keyed values never share a container
      throw new XmlBuilderException("Unable to insert " + sibling + " next to " + node);
    }
    if (node.isKeyed() && !node.getKey().equals(sibling.getKey())) {
      // object keys are unordered: a sibling with a different key is just another key
      appendChild(parent, sibling);
      return;
    }
    final Object parentValue = parent.get();
    if (node.isAnonymous()) {
      if (!(parentValue instanceof JSONArray)) {
        throw new XmlBuilderException("Unable to insert sibling of removed JSON node " + node);
      }
      insertNextTo((JSONArray) parentValue, node, sibling, after);
      return;
    }
    if (!(parentValue instanceof JSONObject)) {
      throw new XmlBuilderException("Unable to insert sibling of removed JSON node " + node);
    }
    final JSONObject object = (JSONObject) parentValue;
    final Object existing = object.opt(node.getKey());
    if (null == existing) {
      throw new XmlBuilderException("Unable to insert sibling of removed JSON node " + node);
    }
    if (existing instanceof JSONArray) {
      insertNextTo((JSONArray) existing, node, sibling, after);
    } else {
      final JSONArray items = new JSONArray();
      if (after) {
        items.put(existing);
        items.put(sibling.value());
      } else {
        items.put(sibling.value());
        items.put(existing);
      }
      object.put(node.getKey(), items);
      sibling.attach(parent, after ? 1 : 0);
      node.relocate(after ? 0 : 1, existing);
    }
  }

  private void replace(JsonJsonNode node, Object replacement) throws XmlBuilderException {
    if (!node.isAttached()) {
      node.update(replacement);
      return;
    }
    final Object parentValue = node.getParent().get();
    if (node.isKeyed()) {
      final JSONObject object = (JSONObject) parentValue;
      final Object existing = object.opt(node.getKey());
      if (existing instanceof JSONArray) {
        final JSONArray items = (JSONArray) existing;
        final int index = indexOf(node, items);
        items.put(index, replacement);
        node.relocate(index, replacement);
      } else {
        object.put(node.getKey(), replacement);
        node.update(replacement);
      }
    } else {
      final JSONArray items = (JSONArray) parentValue;
      final int index = indexOf(node, items);
      items.put(index, replacement);
      node.relocate(index, replacement);
    }
  }

  private static void insertNextTo(
      JSONArray items, JsonJsonNode node, JsonJsonNode sibling, boolean after)
      throws XmlBuilderException {
    final int index = indexOf(node, items);
    final int at = after ? index + 1 : index;
    insert(items, at, sibling.value());
    sibling.attach(node.getParent(), at);
    if (!after) {
      node.relocate(index + 1, items.opt(index + 1));
    }
  }

  /** org.json arrays have no positional insert: append and shift the tail right. */
  private static void insert(JSONArray items, int index, Object element) {
    items.put(element);
    for (int i = items.length() - 1; i > index; i--) {
      items.put(i, items.opt(i - 1));
    }
    items.put(index, element);
  }

  private static void removeFrom(JSONArray items, JsonJsonNode node) {
    final int index = node.indexIn(items);
    if (-1 != index) {
      items.remove(index);
    }
  }

  private static int indexOf(JsonJsonNode node, JSONArray items) throws XmlBuilderException {
    final int index = node.indexIn(items);
    if (-1 == index) {
      throw new XmlBuilderException("JSON node no longer exists: " + node);
    }
    return index;
  }

  private static Object typed(Object current, String text) {
    if (current instanceof Number && JSON_NUMBER.matcher(text).matches()) {
      // convert as the org.json parser does, so the value is similar to reading the same JSON
      return JSONObject.stringToValue(text);
    }
    if (current instanceof Boolean && ("true".equals(text) || "false".equals(text))) {
      return Boolean.valueOf(text);
    }
    return text;
  }

  private static boolean isScalar(Object value) {
    return !(value instanceof JSONObject) && !(value instanceof JSONArray);
  }

  private static boolean isEmptyContainer(Object value) {
    return (value instanceof JSONObject && ((JSONObject) value).isEmpty())
        || (value instanceof JSONArray && ((JSONArray) value).isEmpty());
  }

  private static void checkName(QName name) throws XmlBuilderException {
    final String namespace = name.getNamespaceURI();
    if (!XMLConstants.NULL_NS_URI.equals(namespace)
        && !JsonJsonNode.ANONYMOUS_NAMESPACE.equals(namespace)) {
      throw new XmlBuilderException("JSON keys cannot be namespaced: " + name);
    }
  }

  private static void checkDetached(JsonJsonNode node) throws XmlBuilderException {
    if (node.isAttached()) {
      throw new XmlBuilderException("JSON node is already attached: " + node);
    }
  }
}
