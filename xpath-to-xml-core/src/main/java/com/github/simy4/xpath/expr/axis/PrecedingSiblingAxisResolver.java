/*
 * Copyright 2021 Alex Simkin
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
package com.github.simy4.xpath.expr.axis;

import com.github.simy4.xpath.XmlBuilderException;
import com.github.simy4.xpath.navigator.Navigator;
import com.github.simy4.xpath.navigator.Node;
import com.github.simy4.xpath.view.NodeView;

import javax.xml.namespace.QName;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;

/**
 * Resolves {@code preceding-sibling::} and {@code preceding::} axes. These are reverse axes, so
 * nodes come in reverse document order: position 1 is the nearest node.
 */
public class PrecedingSiblingAxisResolver extends AbstractAxisResolver {

  private static final long serialVersionUID = 1L;

  private final boolean sibling;

  public PrecedingSiblingAxisResolver(QName name, boolean sibling) {
    super(name);
    this.sibling = sibling;
  }

  @Override
  protected <N extends Node> Iterable<? extends N> traverseAxis(
      Navigator<N> navigator, NodeView<N> view) {
    return () -> preceding(navigator, view.getNode());
  }

  private <N extends Node> Iterator<N> preceding(Navigator<N> navigator, N node) {
    final N parent = navigator.parentOf(node);
    if (null == parent) {
      return Collections.emptyIterator();
    }
    final List<N> preceding = new ArrayList<>();
    for (N child : navigator.elementsOf(parent)) {
      if (node.equals(child)) {
        Collections.reverse(preceding);
        return preceding.iterator();
      }
      if (sibling) {
        preceding.add(child);
      } else {
        addDescendantsOrSelf(navigator, child, preceding);
      }
    }
    // context node is not an element (e.g. an attribute) and has no siblings
    return Collections.emptyIterator();
  }

  private static <N extends Node> void addDescendantsOrSelf(
      Navigator<N> navigator, N node, List<N> nodes) {
    nodes.add(node);
    for (N child : navigator.elementsOf(node)) {
      addDescendantsOrSelf(navigator, child, nodes);
    }
  }

  /**
   * Creates new preceding sibling. The first node goes right before the context node. Any other
   * position goes farther than every existing node of this axis: before the first preceding sibling
   * that matches.
   */
  @Override
  public <N extends Node> NodeView<N> createAxisNode(
      Navigator<N> navigator, NodeView<N> node, int position) throws XmlBuilderException {
    if (isWildcard()) {
      throw new XmlBuilderException("Wildcard elements cannot be created");
    }
    final N nodeNode = node.getNode();
    final N parent = navigator.parentOf(nodeNode);
    if (null == parent) {
      throw new XmlBuilderException("Unable to create sibling of " + nodeNode);
    }
    N anchor = null;
    for (N child : navigator.elementsOf(parent)) {
      if (nodeNode.equals(child)) {
        final N newElement = navigator.createElement(parent, name);
        navigator.appendPrev(null == anchor ? nodeNode : anchor, newElement);
        return new NodeView<>(newElement, position);
      }
      if (position > 1 && null == anchor && matches(navigator, child, !sibling)) {
        anchor = child;
      }
    }
    // context node is not an element (e.g. an attribute) and has no siblings
    throw new XmlBuilderException("Unable to create sibling of " + nodeNode);
  }

  @Override
  public String toString() {
    return (sibling ? "preceding-sibling::" : "preceding::") + super.toString();
  }
}
