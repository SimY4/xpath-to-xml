/*
 * Copyright 2017-2021 Alex Simkin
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
package com.github.simy4.xpath.dom.navigator;

import com.github.simy4.xpath.XmlBuilderException;
import com.github.simy4.xpath.navigator.Navigator;
import org.w3c.dom.Attr;
import org.w3c.dom.DOMException;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;

import javax.xml.XMLConstants;
import javax.xml.namespace.QName;

import java.util.Collections;
import java.util.stream.IntStream;

public final class DomNavigator implements Navigator<DomNode> {

  private final Document document;

  public DomNavigator(Node xml) {
    this.document =
        Node.DOCUMENT_NODE == xml.getNodeType() ? (Document) xml : xml.getOwnerDocument();
  }

  @Override
  public DomNode root() {
    return new DomNode(document);
  }

  @Override
  public DomNode parentOf(DomNode node) {
    final Node wrappedNode = node.getNode();
    final Node parent =
        Node.ATTRIBUTE_NODE == wrappedNode.getNodeType()
            ? ((Attr) wrappedNode).getOwnerElement()
            : wrappedNode.getParentNode();
    return null == parent ? null : new DomNode(parent);
  }

  @Override
  public Iterable<DomNode> elementsOf(final DomNode parent) {
    return new DomElementsIterable(parent.getNode());
  }

  @Override
  public Iterable<DomNode> attributesOf(DomNode parent) {
    final NamedNodeMap attributes = parent.getNode().getAttributes();
    if (null == attributes) {
      return Collections.emptyList();
    }
    return () ->
        IntStream.range(0, attributes.getLength())
            .mapToObj(attributes::item)
            .filter(attr -> !isNamespaceDeclaration(attr))
            .map(DomNode::new)
            .iterator();
  }

  private static boolean isNamespaceDeclaration(Node attr) {
    if (XMLConstants.XMLNS_ATTRIBUTE_NS_URI.equals(attr.getNamespaceURI())) {
      return true;
    }
    // namespace unaware DOM keeps namespace declarations as plain attributes
    final String name = attr.getNodeName();
    return null == attr.getLocalName()
        && null != name
        && (XMLConstants.XMLNS_ATTRIBUTE.equals(name)
            || name.startsWith(XMLConstants.XMLNS_ATTRIBUTE + ':'));
  }

  @Override
  public DomNode createAttribute(DomNode parent, QName attribute) throws XmlBuilderException {
    try {
      Attr attr;
      if (XMLConstants.NULL_NS_URI.equals(attribute.getNamespaceURI())) {
        attr = document.createAttribute(attribute.getLocalPart());
      } else {
        attr = document.createAttributeNS(attribute.getNamespaceURI(), attribute.getLocalPart());
        attr.setPrefix(attribute.getPrefix());
      }
      return new DomNode(attr);
    } catch (DOMException de) {
      throw new XmlBuilderException("Unable to create attribute: " + attribute, de);
    }
  }

  @Override
  public DomNode createElement(DomNode parent, QName element) throws XmlBuilderException {
    try {
      final Element elem;
      if (XMLConstants.NULL_NS_URI.equals(element.getNamespaceURI())) {
        elem = document.createElement(element.getLocalPart());
      } else {
        elem = document.createElementNS(element.getNamespaceURI(), element.getLocalPart());
        elem.setPrefix(element.getPrefix());
      }
      return new DomNode(elem);
    } catch (DOMException de) {
      throw new XmlBuilderException("Unable to create element: " + element, de);
    }
  }

  @Override
  public void setText(DomNode node, String text) {
    if (Node.DOCUMENT_NODE == node.getNode().getNodeType()) {
      throw new XmlBuilderException("Unable to set text content to a document node " + node);
    }
    try {
      node.getNode().setTextContent(text);
    } catch (DOMException de) {
      throw new XmlBuilderException("Unable to set text content to " + node, de);
    }
  }

  @Override
  public void appendChild(DomNode parent, DomNode node) throws XmlBuilderException {
    final Node parentNode = parent.getNode();
    try {
      Node nodeNode = node.getNode();
      switch (nodeNode.getNodeType()) {
        case Node.ATTRIBUTE_NODE:
          if (Node.ELEMENT_NODE != parentNode.getNodeType()) {
            throw new XmlBuilderException(
                "Unable to append attribute to a non-element node " + parent);
          }
          ((Element) parentNode).setAttributeNode((Attr) nodeNode);
          break;
        case Node.ELEMENT_NODE:
          parentNode.appendChild(nodeNode);
          break;
        default:
          throw new XmlBuilderException("Unable to append child to " + parent);
      }
    } catch (DOMException de) {
      throw new XmlBuilderException("Unable to append child: " + node, de);
    }
  }

  @Override
  public void appendNext(DomNode node, DomNode append) throws XmlBuilderException {
    final Node refNode = node.getNode();
    if (Node.ELEMENT_NODE != refNode.getNodeType()) {
      throw new XmlBuilderException("Unable to append to a non-element node " + refNode);
    }
    final Node parent = refNode.getParentNode();
    if (null == parent) {
      throw new XmlBuilderException("Unable to append - no parent found of " + refNode);
    }
    try {
      final Node nextNode = refNode.getNextSibling();
      if (null == nextNode) {
        parent.appendChild(append.getNode());
      } else {
        parent.insertBefore(append.getNode(), nextNode);
      }
    } catch (DOMException de) {
      throw new XmlBuilderException("Unable to append next: " + node, de);
    }
  }

  @Override
  public void appendPrev(DomNode node, DomNode prepend) throws XmlBuilderException {
    final Node refNode = node.getNode();
    if (Node.ELEMENT_NODE != refNode.getNodeType()) {
      throw new XmlBuilderException("Unable to prepend to a non-element node " + refNode);
    }
    final Node parent = refNode.getParentNode();
    if (null == parent) {
      throw new XmlBuilderException("Unable to prepend - no parent found of " + refNode);
    }
    try {
      parent.insertBefore(prepend.getNode(), refNode);
    } catch (DOMException de) {
      throw new XmlBuilderException("Unable to append prev: " + node, de);
    }
  }

  @Override
  public void remove(DomNode node) {
    try {
      final Node wrappedNode = node.getNode();
      if (wrappedNode.getNodeType() == Node.ATTRIBUTE_NODE) {
        final Attr attr = (Attr) wrappedNode;
        final Element parent = attr.getOwnerElement();
        if (null == parent) {
          throw new XmlBuilderException(
              "Unable to remove attribute " + node + ". Node either root or in detached state");
        }
        parent.removeAttributeNode(attr);
      } else {
        final Node parent = wrappedNode.getParentNode();
        if (null == parent) {
          throw new XmlBuilderException(
              "Unable to remove node " + node + ". Node either root or in detached state");
        }
        parent.removeChild(wrappedNode);
      }
    } catch (DOMException de) {
      throw new XmlBuilderException("Unable to remove child node " + node, de);
    }
  }
}
