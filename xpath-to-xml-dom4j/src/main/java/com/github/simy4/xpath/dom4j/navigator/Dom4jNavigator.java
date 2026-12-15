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
package com.github.simy4.xpath.dom4j.navigator;

import com.github.simy4.xpath.XmlBuilderException;
import com.github.simy4.xpath.dom4j.navigator.node.Dom4jAttribute;
import com.github.simy4.xpath.dom4j.navigator.node.Dom4jDocument;
import com.github.simy4.xpath.dom4j.navigator.node.Dom4jElement;
import com.github.simy4.xpath.dom4j.navigator.node.Dom4jNode;
import com.github.simy4.xpath.navigator.Navigator;
import org.dom4j.DocumentHelper;
import org.dom4j.Element;
import org.dom4j.Namespace;
import org.dom4j.Node;

import javax.xml.namespace.QName;

public final class Dom4jNavigator implements Navigator<Dom4jNode> {

  private final Dom4jDocument xml;

  public Dom4jNavigator(Dom4jDocument xml) {
    this.xml = xml;
  }

  @Override
  public Dom4jNode root() {
    return xml;
  }

  @Override
  public Dom4jNode parentOf(Dom4jNode node) {
    return node.getParent();
  }

  @Override
  public Iterable<? extends Dom4jNode> elementsOf(final Dom4jNode parent) {
    return parent.elements();
  }

  @Override
  public Iterable<? extends Dom4jNode> attributesOf(final Dom4jNode parent) {
    return parent.attributes();
  }

  @Override
  public Dom4jNode createAttribute(Dom4jNode parent, QName attribute) throws XmlBuilderException {
    var wrappedNode = parent.getNode();
    if (Node.ELEMENT_NODE != wrappedNode.getNodeType()) {
      throw new XmlBuilderException("Unable to create attribute to a non-element node " + parent);
    }
    final var attributeName =
        DocumentHelper.createQName(
            attribute.getLocalPart(),
            new Namespace(attribute.getPrefix(), attribute.getNamespaceURI()));
    return new Dom4jAttribute(
        DocumentHelper.createAttribute((Element) wrappedNode, attributeName, ""));
  }

  @Override
  public Dom4jNode createElement(Dom4jNode parent, QName element) {
    final var elementName =
        DocumentHelper.createQName(
            element.getLocalPart(), new Namespace(element.getPrefix(), element.getNamespaceURI()));
    return new Dom4jElement(DocumentHelper.createElement(elementName));
  }

  @Override
  public void setText(Dom4jNode node, String text) {
    final var wrappedNode = node.getNode();
    try {
      if (Node.ELEMENT_NODE == wrappedNode.getNodeType()) {
        ((Element) wrappedNode).clearContent();
      }
      wrappedNode.setText(text);
    } catch (UnsupportedOperationException uoe) {
      throw new XmlBuilderException("Unable to set text content to " + node, uoe);
    }
  }

  @Override
  public void appendPrev(Dom4jNode node, Dom4jNode prepend) throws XmlBuilderException {
    insertSibling(node, prepend, 0);
  }

  @Override
  public void appendChild(Dom4jNode parent, Dom4jNode node) throws XmlBuilderException {
    parent.appendChild(node);
  }

  @Override
  public void appendNext(Dom4jNode node, Dom4jNode append) throws XmlBuilderException {
    insertSibling(node, append, 1);
  }

  private static void insertSibling(Dom4jNode node, Dom4jNode sibling, int offset)
      throws XmlBuilderException {
    final var wrappedNode = node.getNode();
    final var siblingNode = sibling.getNode();
    if (Node.ELEMENT_NODE != wrappedNode.getNodeType()
        || Node.ELEMENT_NODE != siblingNode.getNodeType()) {
      throw new XmlBuilderException("Unable to insert " + sibling + " as a sibling of " + node);
    }
    final var parent = wrappedNode.getParent();
    if (null == parent) {
      throw new XmlBuilderException("Unable to insert sibling - no parent found of " + node);
    }
    final var content = parent.content();
    content.add(content.indexOf(wrappedNode) + offset, siblingNode);
  }

  @Override
  @SuppressWarnings("ReferenceEquality") // the very root element, not an equal one
  public void remove(Dom4jNode node) {
    final var wrappedNode = node.getNode();
    final var parent = wrappedNode.getParent();
    final var document = wrappedNode.getDocument();
    if (parent != null) {
      parent.remove(wrappedNode);
    } else if (null != document && wrappedNode == document.getRootElement()) {
      document.remove(wrappedNode);
    } else {
      throw new XmlBuilderException(
          "Unable to remove node " + node + ". Node either document or in detached state");
    }
  }
}
