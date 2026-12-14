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
import jakarta.json.JsonReader;
import jakarta.json.JsonValue;
import jakarta.json.spi.JsonProvider;

import javax.xml.XMLConstants;
import javax.xml.namespace.QName;

import java.io.StringReader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Jakarta JSON model navigator.
 *
 * <p>Maps JSON onto the XPath data model as natural JSON: an object key is a child element, an
 * array under a key holds repeated sibling elements of that name, keys with scalar values are also
 * attributes, and items of arrays not stored under a key are anonymous elements.
 *
 * <p>Jakarta JSON values are immutable: the navigator works over a mutable mirror of the document
 * (see {@link JakartaJsonNode#root}) that is converted back once all effects are applied.
 *
 * @author Alex Simkin
 * @since 1.0
 */
public class JakartaJsonNavigator implements Navigator<JakartaJsonNode> {

  private static final Pattern JSON_NUMBER =
      Pattern.compile("-?(?:0|[1-9]\\d*)(?:\\.\\d+)?(?:[eE][+-]?\\d+)?");

  private final JsonProvider jsonProvider;
  private final JakartaJsonNode json;

  public JakartaJsonNavigator(JsonProvider jsonProvider, JakartaJsonNode json) {
    this.jsonProvider = jsonProvider;
    this.json = json;
  }

  @Override
  public JakartaJsonNode root() {
    return json;
  }

  @Override
  public JakartaJsonNode parentOf(JakartaJsonNode node) {
    return node.getParent();
  }

  @Override
  public Iterable<? extends JakartaJsonNode> elementsOf(JakartaJsonNode parent) {
    final Object value = parent.get();
    final List<JakartaJsonNode> children = new ArrayList<>();
    if (MutableJson.isObject(value)) {
      final Map<String, Object> object = MutableJson.object(value);
      for (String key : new ArrayList<>(object.keySet())) {
        final Object child = object.get(key);
        if (MutableJson.isArray(child)) {
          final List<Object> items = MutableJson.array(child);
          for (int i = 0; i < items.size(); i++) {
            children.add(JakartaJsonNode.keyed(parent, key, i, items.get(i), false));
          }
        } else {
          children.add(JakartaJsonNode.keyed(parent, key, -1, child, false));
        }
      }
    } else if (MutableJson.isArray(value)) {
      final List<Object> items = MutableJson.array(value);
      for (int i = 0; i < items.size(); i++) {
        children.add(JakartaJsonNode.anonymous(parent, i, items.get(i)));
      }
    }
    return children;
  }

  @Override
  public Iterable<? extends JakartaJsonNode> attributesOf(JakartaJsonNode parent) {
    final Object value = parent.get();
    if (!MutableJson.isObject(value)) {
      return Collections.emptyList();
    }
    final Map<String, Object> object = MutableJson.object(value);
    final List<JakartaJsonNode> attributes = new ArrayList<>();
    for (String key : new ArrayList<>(object.keySet())) {
      final Object child = object.get(key);
      if (MutableJson.isScalar(child)) {
        attributes.add(JakartaJsonNode.keyed(parent, key, -1, child, true));
      }
    }
    return attributes;
  }

  @Override
  public JakartaJsonNode createAttribute(JakartaJsonNode parent, QName attribute)
      throws XmlBuilderException {
    checkName(attribute);
    if (JakartaJsonNode.ANONYMOUS.equals(attribute)) {
      throw new XmlBuilderException("Unable to create anonymous attribute");
    }
    return JakartaJsonNode.detachedKeyed(
        parent, attribute.getLocalPart(), jsonProvider.createValue(""), true);
  }

  @Override
  public JakartaJsonNode createElement(JakartaJsonNode parent, QName element)
      throws XmlBuilderException {
    checkName(element);
    return JakartaJsonNode.ANONYMOUS.equals(element)
        ? JakartaJsonNode.detachedAnonymous(parent, new LinkedHashMap<>())
        : JakartaJsonNode.detachedKeyed(
            parent, element.getLocalPart(), new LinkedHashMap<>(), false);
  }

  @Override
  public void setText(JakartaJsonNode node, String text) throws XmlBuilderException {
    if (node.isRoot()) {
      throw new XmlBuilderException("Unable to set text to JSON document root");
    }
    final Object current = node.get();
    final Object replacement;
    if (MutableJson.isNull(current) || MutableJson.isEmptyContainer(current)) {
      replacement = jsonProvider.createValue(text);
    } else if (MutableJson.isScalar(current)) {
      replacement = typed(current, text);
    } else {
      throw new XmlBuilderException(
          "Unable to set text to non-empty JSON "
              + (MutableJson.isObject(current) ? "object" : "array")
              + ": "
              + node);
    }
    replace(node, replacement);
  }

  @Override
  public void appendChild(JakartaJsonNode parent, JakartaJsonNode node) throws XmlBuilderException {
    checkDetached(node);
    if (node.isAnonymous()) {
      throw new XmlBuilderException("Unable to append anonymous JSON element to " + parent);
    }
    Object parentValue = parent.get();
    if (MutableJson.isNull(parentValue)) {
      if (parent.isRoot()) {
        throw new XmlBuilderException("Unable to append child to null JSON document");
      }
      replace(parent, new LinkedHashMap<>());
      parentValue = parent.get();
    }
    if (!MutableJson.isObject(parentValue)) {
      throw new XmlBuilderException(
          "Unable to append " + node.getKey() + " to non-object JSON: " + parent);
    }
    final Map<String, Object> object = MutableJson.object(parentValue);
    final String key = node.getKey();
    final Object existing = object.get(key);
    if (null == existing) {
      object.put(key, node.value());
      node.attach(parent, -1);
    } else if (node.isAttribute()) {
      throw new XmlBuilderException(
          "Unable to create attribute " + key + ": key already holds " + existing);
    } else if (MutableJson.isArray(existing)) {
      final List<Object> items = MutableJson.array(existing);
      items.add(node.value());
      node.attach(parent, items.size() - 1);
    } else {
      final List<Object> items = new ArrayList<>();
      items.add(existing);
      items.add(node.value());
      object.put(key, items);
      node.attach(parent, 1);
    }
  }

  @Override
  public void appendNext(JakartaJsonNode node, JakartaJsonNode append) throws XmlBuilderException {
    insertSibling(node, append, true);
  }

  @Override
  public void appendPrev(JakartaJsonNode node, JakartaJsonNode prepend) throws XmlBuilderException {
    insertSibling(node, prepend, false);
  }

  @Override
  public void remove(JakartaJsonNode node) throws XmlBuilderException {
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
      if (!MutableJson.isObject(parentValue)) {
        return;
      }
      final Map<String, Object> object = MutableJson.object(parentValue);
      final Object existing = object.get(node.getKey());
      if (MutableJson.isArray(existing)) {
        removeFrom(MutableJson.array(existing), node);
      } else if (null != existing) {
        object.remove(node.getKey());
      }
    } else if (MutableJson.isArray(parentValue)) {
      removeFrom(MutableJson.array(parentValue), node);
    }
  }

  private void insertSibling(JakartaJsonNode node, JakartaJsonNode sibling, boolean after)
      throws XmlBuilderException {
    checkDetached(sibling);
    if (node.isRoot() || !node.isAttached()) {
      throw new XmlBuilderException("Unable to insert sibling of " + node);
    }
    final JakartaJsonNode parent = node.getParent();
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
      if (!MutableJson.isArray(parentValue)) {
        throw new XmlBuilderException("Unable to insert sibling of removed JSON node " + node);
      }
      insertNextTo(MutableJson.array(parentValue), node, sibling, after);
      return;
    }
    if (!MutableJson.isObject(parentValue)) {
      throw new XmlBuilderException("Unable to insert sibling of removed JSON node " + node);
    }
    final Map<String, Object> object = MutableJson.object(parentValue);
    final Object existing = object.get(node.getKey());
    if (null == existing) {
      throw new XmlBuilderException("Unable to insert sibling of removed JSON node " + node);
    }
    if (MutableJson.isArray(existing)) {
      insertNextTo(MutableJson.array(existing), node, sibling, after);
    } else {
      final List<Object> items = new ArrayList<>();
      if (after) {
        items.add(existing);
        items.add(sibling.value());
      } else {
        items.add(sibling.value());
        items.add(existing);
      }
      object.put(node.getKey(), items);
      sibling.attach(parent, after ? 1 : 0);
      node.relocate(after ? 0 : 1, existing);
    }
  }

  private void replace(JakartaJsonNode node, Object replacement) throws XmlBuilderException {
    if (!node.isAttached()) {
      node.update(replacement);
      return;
    }
    final Object parentValue = node.getParent().get();
    if (node.isKeyed()) {
      final Map<String, Object> object = MutableJson.object(parentValue);
      final Object existing = object.get(node.getKey());
      if (MutableJson.isArray(existing)) {
        final List<Object> items = MutableJson.array(existing);
        final int index = indexOf(node, items);
        items.set(index, replacement);
        node.relocate(index, replacement);
      } else {
        object.put(node.getKey(), replacement);
        node.update(replacement);
      }
    } else {
      final List<Object> items = MutableJson.array(parentValue);
      final int index = indexOf(node, items);
      items.set(index, replacement);
      node.relocate(index, replacement);
    }
  }

  private static void insertNextTo(
      List<Object> items, JakartaJsonNode node, JakartaJsonNode sibling, boolean after)
      throws XmlBuilderException {
    final int index = indexOf(node, items);
    final int at = after ? index + 1 : index;
    items.add(at, sibling.value());
    sibling.attach(node.getParent(), at);
    if (!after) {
      node.relocate(index + 1, items.get(index + 1));
    }
  }

  private static void removeFrom(List<Object> items, JakartaJsonNode node) {
    final int index = node.indexIn(items);
    if (-1 != index) {
      items.remove(index);
    }
  }

  private static int indexOf(JakartaJsonNode node, List<Object> items) throws XmlBuilderException {
    final int index = node.indexIn(items);
    if (-1 == index) {
      throw new XmlBuilderException("JSON node no longer exists: " + node);
    }
    return index;
  }

  private JsonValue typed(Object current, String text) {
    if (MutableJson.isNumber(current) && JSON_NUMBER.matcher(text).matches()) {
      // read as the provider does, so the value equals reading the same JSON (scale included)
      try (JsonReader reader = jsonProvider.createReader(new StringReader(text))) {
        return reader.readValue();
      }
    }
    if (MutableJson.isBoolean(current) && ("true".equals(text) || "false".equals(text))) {
      return Boolean.parseBoolean(text) ? JsonValue.TRUE : JsonValue.FALSE;
    }
    return jsonProvider.createValue(text);
  }

  private static void checkName(QName name) throws XmlBuilderException {
    final String namespace = name.getNamespaceURI();
    if (!XMLConstants.NULL_NS_URI.equals(namespace)
        && !JakartaJsonNode.ANONYMOUS_NAMESPACE.equals(namespace)) {
      throw new XmlBuilderException("JSON keys cannot be namespaced: " + name);
    }
  }

  private static void checkDetached(JakartaJsonNode node) throws XmlBuilderException {
    if (node.isAttached()) {
      throw new XmlBuilderException("JSON node is already attached: " + node);
    }
  }
}
