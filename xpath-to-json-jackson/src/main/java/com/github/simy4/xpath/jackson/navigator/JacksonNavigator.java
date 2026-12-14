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
package com.github.simy4.xpath.jackson.navigator;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.ObjectReader;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.BooleanNode;
import com.fasterxml.jackson.databind.node.DecimalNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.databind.node.TextNode;
import com.github.simy4.xpath.XmlBuilderException;
import com.github.simy4.xpath.navigator.Navigator;

import javax.xml.XMLConstants;
import javax.xml.namespace.QName;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Jackson model navigator.
 *
 * <p>Maps JSON onto the XPath data model as natural JSON: an object key is a child element, an
 * array under a key holds repeated sibling elements of that name, keys with scalar values are also
 * attributes, and items of arrays not stored under a key are anonymous elements.
 *
 * @author Alex Simkin
 * @since 1.0
 */
public class JacksonNavigator implements Navigator<JacksonNode> {

  private static final Pattern JSON_NUMBER =
      Pattern.compile("-?(?:0|[1-9]\\d*)(?:\\.\\d+)?(?:[eE][+-]?\\d+)?");

  private static final ObjectReader NUMBER_READER = new ObjectMapper().reader();

  private static final JsonNodeFactory FACTORY = JsonNodeFactory.instance;

  private final JacksonNode json;

  public JacksonNavigator(JacksonNode json) {
    this.json = json;
  }

  @Override
  public JacksonNode root() {
    return json;
  }

  @Override
  public JacksonNode parentOf(JacksonNode node) {
    return node.getParent();
  }

  @Override
  public Iterable<? extends JacksonNode> elementsOf(JacksonNode parent) {
    final JsonNode value = parent.get();
    if (null == value) {
      return Collections.emptyList();
    }
    final List<JacksonNode> children = new ArrayList<>();
    if (value.isObject()) {
      for (Map.Entry<String, JsonNode> field : value.properties()) {
        final JsonNode child = field.getValue();
        if (child.isArray()) {
          for (int i = 0; i < child.size(); i++) {
            children.add(JacksonNode.keyed(parent, field.getKey(), i, child.get(i), false));
          }
        } else {
          children.add(JacksonNode.keyed(parent, field.getKey(), -1, child, false));
        }
      }
    } else if (value.isArray()) {
      for (int i = 0; i < value.size(); i++) {
        children.add(JacksonNode.anonymous(parent, i, value.get(i)));
      }
    }
    return children;
  }

  @Override
  public Iterable<? extends JacksonNode> attributesOf(JacksonNode parent) {
    final JsonNode value = parent.get();
    if (null == value || !value.isObject()) {
      return Collections.emptyList();
    }
    final List<JacksonNode> attributes = new ArrayList<>();
    for (Map.Entry<String, JsonNode> field : value.properties()) {
      if (field.getValue().isValueNode()) {
        attributes.add(JacksonNode.keyed(parent, field.getKey(), -1, field.getValue(), true));
      }
    }
    return attributes;
  }

  @Override
  public JacksonNode createAttribute(JacksonNode parent, QName attribute)
      throws XmlBuilderException {
    checkName(attribute);
    if (JacksonNode.ANONYMOUS.equals(attribute)) {
      throw new XmlBuilderException("Unable to create anonymous attribute");
    }
    return JacksonNode.detachedKeyed(parent, attribute.getLocalPart(), new TextNode(""), true);
  }

  @Override
  public JacksonNode createElement(JacksonNode parent, QName element) throws XmlBuilderException {
    checkName(element);
    return JacksonNode.ANONYMOUS.equals(element)
        ? JacksonNode.detachedAnonymous(parent, FACTORY.objectNode())
        : JacksonNode.detachedKeyed(parent, element.getLocalPart(), FACTORY.objectNode(), false);
  }

  @Override
  public void setText(JacksonNode node, String text) throws XmlBuilderException {
    if (node.isRoot()) {
      throw new XmlBuilderException("Unable to set text to JSON document root");
    }
    final JsonNode current = node.get();
    final JsonNode replacement;
    if (null == current
        || current.isNull()
        || current.isMissingNode()
        || (current.isContainerNode() && current.isEmpty())) {
      replacement = new TextNode(text);
    } else if (current.isValueNode()) {
      replacement = typed(current, text);
    } else {
      throw new XmlBuilderException(
          "Unable to set text to non-empty JSON "
              + (current.isObject() ? "object" : "array")
              + ": "
              + node);
    }
    replace(node, replacement);
  }

  @Override
  public void appendChild(JacksonNode parent, JacksonNode node) throws XmlBuilderException {
    checkDetached(node);
    if (node.isAnonymous()) {
      throw new XmlBuilderException("Unable to append anonymous JSON element to " + parent);
    }
    JsonNode parentValue = parent.get();
    if (null == parentValue || parentValue.isNull() || parentValue.isMissingNode()) {
      if (parent.isRoot()) {
        throw new XmlBuilderException("Unable to append child to null JSON document");
      }
      replace(parent, FACTORY.objectNode());
      parentValue = parent.get();
    }
    if (!parentValue.isObject()) {
      throw new XmlBuilderException(
          "Unable to append " + node.getKey() + " to non-object JSON: " + parent);
    }
    final ObjectNode object = (ObjectNode) parentValue;
    final String key = node.getKey();
    final JsonNode existing = object.get(key);
    if (null == existing) {
      object.set(key, node.value());
      node.attach(parent, -1);
    } else if (node.isAttribute()) {
      throw new XmlBuilderException(
          "Unable to create attribute " + key + ": key already holds " + existing);
    } else if (existing.isArray()) {
      final ArrayNode items = (ArrayNode) existing;
      items.add(node.value());
      node.attach(parent, items.size() - 1);
    } else {
      final ArrayNode items = FACTORY.arrayNode();
      items.add(existing);
      items.add(node.value());
      object.set(key, items);
      node.attach(parent, 1);
    }
  }

  @Override
  public void appendNext(JacksonNode node, JacksonNode append) throws XmlBuilderException {
    insertSibling(node, append, true);
  }

  @Override
  public void appendPrev(JacksonNode node, JacksonNode prepend) throws XmlBuilderException {
    insertSibling(node, prepend, false);
  }

  @Override
  public void remove(JacksonNode node) throws XmlBuilderException {
    if (node.isRoot()) {
      throw new XmlBuilderException("Unable to remove JSON document root");
    }
    if (!node.isAttached()) {
      throw new XmlBuilderException("Unable to remove detached JSON node " + node);
    }
    // removal below locates the value by node index hint and identity, not via the removed flag
    node.markRemoved();
    final JsonNode parentValue = node.getParent().get();
    if (null == parentValue) {
      return;
    }
    if (node.isKeyed()) {
      if (!parentValue.isObject()) {
        return;
      }
      final ObjectNode object = (ObjectNode) parentValue;
      final JsonNode existing = object.get(node.getKey());
      if (null != existing && existing.isArray()) {
        removeFrom((ArrayNode) existing, node);
      } else if (null != existing) {
        object.remove(node.getKey());
      }
    } else if (parentValue.isArray()) {
      removeFrom((ArrayNode) parentValue, node);
    }
  }

  private void insertSibling(JacksonNode node, JacksonNode sibling, boolean after)
      throws XmlBuilderException {
    checkDetached(sibling);
    if (node.isRoot() || !node.isAttached()) {
      throw new XmlBuilderException("Unable to insert sibling of " + node);
    }
    final JacksonNode parent = node.getParent();
    if (node.isAnonymous() != sibling.isAnonymous()) {
      // anonymous items and keyed values never share a container
      throw new XmlBuilderException("Unable to insert " + sibling + " next to " + node);
    }
    if (node.isKeyed() && !node.getKey().equals(sibling.getKey())) {
      // object keys are unordered: a sibling with a different key is just another key
      appendChild(parent, sibling);
      return;
    }
    final JsonNode parentValue = parent.get();
    if (null == parentValue
        || (node.isAnonymous() ? !parentValue.isArray() : !parentValue.isObject())) {
      throw new XmlBuilderException("Unable to insert sibling of removed JSON node " + node);
    }
    if (node.isAnonymous()) {
      insertNextTo((ArrayNode) parentValue, node, sibling, after);
      return;
    }
    final ObjectNode object = (ObjectNode) parentValue;
    final JsonNode existing = object.get(node.getKey());
    if (null == existing) {
      throw new XmlBuilderException("Unable to insert sibling of removed JSON node " + node);
    }
    if (existing.isArray()) {
      insertNextTo((ArrayNode) existing, node, sibling, after);
    } else {
      final ArrayNode items = FACTORY.arrayNode();
      if (after) {
        items.add(existing);
        items.add(sibling.value());
      } else {
        items.add(sibling.value());
        items.add(existing);
      }
      object.set(node.getKey(), items);
      sibling.attach(parent, after ? 1 : 0);
      node.relocate(after ? 0 : 1, existing);
    }
  }

  private void replace(JacksonNode node, JsonNode replacement) throws XmlBuilderException {
    if (!node.isAttached()) {
      node.update(replacement);
      return;
    }
    final JsonNode parentValue = node.getParent().get();
    if (node.isKeyed()) {
      final ObjectNode object = (ObjectNode) parentValue;
      final JsonNode existing = object.get(node.getKey());
      if (null != existing && existing.isArray()) {
        final ArrayNode items = (ArrayNode) existing;
        final int index = indexOf(node, items);
        items.set(index, replacement);
        node.relocate(index, replacement);
      } else {
        object.set(node.getKey(), replacement);
        node.update(replacement);
      }
    } else {
      final ArrayNode items = (ArrayNode) parentValue;
      final int index = indexOf(node, items);
      items.set(index, replacement);
      node.relocate(index, replacement);
    }
  }

  private static void insertNextTo(
      ArrayNode items, JacksonNode node, JacksonNode sibling, boolean after)
      throws XmlBuilderException {
    final int index = indexOf(node, items);
    final int at = after ? index + 1 : index;
    items.insert(at, sibling.value());
    sibling.attach(node.getParent(), at);
    if (!after) {
      node.relocate(index + 1, items.get(index + 1));
    }
  }

  private static void removeFrom(ArrayNode items, JacksonNode node) {
    final int index = node.indexIn(items);
    if (-1 != index) {
      items.remove(index);
    }
  }

  private static int indexOf(JacksonNode node, ArrayNode items) throws XmlBuilderException {
    final int index = node.indexIn(items);
    if (-1 == index) {
      throw new XmlBuilderException("JSON node no longer exists: " + node);
    }
    return index;
  }

  private static JsonNode typed(JsonNode current, String text) throws XmlBuilderException {
    if (current.isNumber() && JSON_NUMBER.matcher(text).matches()) {
      if (current.isBigDecimal()) {
        return DecimalNode.valueOf(new BigDecimal(text));
      }
      try {
        // parse as Jackson does, so the value equals what reading the same JSON yields
        return NUMBER_READER.readTree(text);
      } catch (JsonProcessingException jpe) {
        throw new XmlBuilderException("Unable to parse JSON number: " + text, jpe);
      }
    }
    if (current.isBoolean() && ("true".equals(text) || "false".equals(text))) {
      return BooleanNode.valueOf(Boolean.parseBoolean(text));
    }
    return new TextNode(text);
  }

  private static void checkName(QName name) throws XmlBuilderException {
    final String namespace = name.getNamespaceURI();
    if (!XMLConstants.NULL_NS_URI.equals(namespace)
        && !JacksonNode.ANONYMOUS_NAMESPACE.equals(namespace)) {
      throw new XmlBuilderException("JSON keys cannot be namespaced: " + name);
    }
  }

  private static void checkDetached(JacksonNode node) throws XmlBuilderException {
    if (node.isAttached()) {
      throw new XmlBuilderException("JSON node is already attached: " + node);
    }
  }
}
