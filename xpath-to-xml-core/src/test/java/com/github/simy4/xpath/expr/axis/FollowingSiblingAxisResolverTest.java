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
package com.github.simy4.xpath.expr.axis;

import com.github.simy4.xpath.XmlBuilderException;
import com.github.simy4.xpath.util.TestNode;
import com.github.simy4.xpath.view.NodeView;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import javax.xml.namespace.QName;

import java.util.stream.Collectors;

import static com.github.simy4.xpath.util.TestNode.node;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import static java.util.Arrays.asList;
import static java.util.stream.StreamSupport.stream;

@MockitoSettings(strictness = Strictness.LENIENT)
class FollowingSiblingAxisResolverTest extends AbstractAxisResolverTest {

  private static final TestNode parentParent = node("parent");

  @BeforeEach
  void setUp() {
    when(navigator.createElement(any(TestNode.class), eq(name)))
        .thenReturn(node(name.getLocalPart()));

    axisResolver = new FollowingSiblingAxisResolver(name, true);
  }

  @Test
  @DisplayName("When following-sibling should return only following sibling nodes")
  void shouldReturnOnlyFollowingSiblingElements() {
    // given
    setUpResolvableAxis();
    axisResolver = new FollowingSiblingAxisResolver(new QName("*", "*"), true);

    // when
    var result = axisResolver.resolveAxis(navigator, parentNode, false);

    // then
    assertThatIterable(result).extracting(NodeView::getNode).containsExactly(node(name));
  }

  @Test
  @DisplayName("When following should return all following sibling nodes")
  void shouldReturnAllFollowingElements() {
    // given
    setUpResolvableAxis();
    axisResolver = new FollowingSiblingAxisResolver(new QName("*", "*"), false);

    // when
    var result = axisResolver.resolveAxis(navigator, parentNode, false);

    // then
    assertThatIterable(result)
        .extracting(NodeView::getNode)
        .containsExactly(node(name), node("node1211"), node("node1212"));
  }

  @Test
  @DisplayName("When there is no parent should return empty")
  void shouldReturnEmptyWhenThereIsNoParent() {
    // given
    doReturn(null).when(navigator).parentOf(parentNode.getNode());
    axisResolver = new FollowingSiblingAxisResolver(new QName("*", "*"), true);

    // when
    var result = axisResolver.resolveAxis(navigator, parentNode, false);

    // then
    assertThatIterable(result).isEmpty();
  }

  @Test
  @DisplayName("When following and there is no parent should return empty")
  void shouldReturnEmptyWhenFollowingAndThereIsNoParent() {
    // given
    doReturn(null).when(navigator).parentOf(parentNode.getNode());
    axisResolver = new FollowingSiblingAxisResolver(new QName("*", "*"), false);

    // when
    var result = axisResolver.resolveAxis(navigator, parentNode, false);

    // then
    assertThatIterable(result).isEmpty();
  }

  @Test
  @DisplayName("Should create element after the last matching sibling")
  void shouldCreateElementAfterLastMatch() {
    // given
    doReturn(parentParent).when(navigator).parentOf(parentNode.getNode());
    doReturn(asList(node(name), parentNode.getNode(), node(name), node("other"), node(name)))
        .when(navigator)
        .elementsOf(parentParent);

    // when
    var result = axisResolver.createAxisNode(navigator, parentNode, 3);

    // then
    assertThat(result.getNode()).isEqualTo(node("name"));
    assertThat(result.getPosition()).isEqualTo(3);
    verify(navigator).appendNext(node(name), node("name"));
    verify(navigator, never()).appendNext(parentNode.getNode(), node("name"));
    verify(navigator, never()).appendNext(node("other"), node("name"));
  }

  @Test
  @DisplayName("When first position should create element right after context")
  void shouldCreateFirstElementNextToContext() {
    // given
    doReturn(parentParent).when(navigator).parentOf(parentNode.getNode());
    doReturn(asList(parentNode.getNode(), node(name))).when(navigator).elementsOf(parentParent);

    // when
    axisResolver.createAxisNode(navigator, parentNode, 1);

    // then
    verify(navigator).appendNext(parentNode.getNode(), node("name"));
  }

  @Test
  @DisplayName("When following should create element after the sibling containing the match")
  void shouldCreateElementAfterSiblingContainingMatch() {
    // given
    doReturn(parentParent).when(navigator).parentOf(parentNode.getNode());
    doReturn(asList(parentNode.getNode(), node("holder"), node("other")))
        .when(navigator)
        .elementsOf(parentParent);
    doReturn(asList(node(name))).when(navigator).elementsOf(node("holder"));
    axisResolver = new FollowingSiblingAxisResolver(name, false);

    // when
    axisResolver.createAxisNode(navigator, parentNode, 2);

    // then
    verify(navigator).appendNext(node("holder"), node("name"));
  }

  @Test
  @DisplayName("When context is not an element should throw on create")
  void shouldThrowOnCreateWhenContextIsNotAnElement() {
    // given
    doReturn(parentParent).when(navigator).parentOf(parentNode.getNode());
    doReturn(asList(node("a1"), node("a2"))).when(navigator).elementsOf(parentParent);

    // when
    assertThatThrownBy(() -> axisResolver.createAxisNode(navigator, parentNode, 1))
        .isInstanceOf(XmlBuilderException.class);
  }

  @Test
  @DisplayName("When there is no parent should throw on create")
  void shouldThrowOnCreateWhenThereIsNoParent() {
    // given
    doReturn(null).when(navigator).parentOf(parentNode.getNode());

    // when
    assertThatThrownBy(() -> axisResolver.createAxisNode(navigator, parentNode, 1))
        .isInstanceOf(XmlBuilderException.class);
  }

  @Test
  @DisplayName("Should create element")
  void shouldCreateElement() {
    // given
    setUpResolvableAxis();
    doReturn(asList(node("node11"), parentNode.getNode())).when(navigator).elementsOf(parentParent);

    // when
    var result = axisResolver.resolveAxis(navigator, parentNode, true);

    // then
    assertThatIterable(result)
        .extracting(NodeView::getNode, NodeView::getPosition)
        .containsExactly(tuple(node("name"), 1));
    verify(navigator).createElement(parentParent, name);
    verify(navigator).appendNext(parentNode.getNode(), node("name"));
  }

  @Test
  @DisplayName("When wildcard namespace should throw")
  @SuppressWarnings("ReturnValueIgnored")
  void shouldThrowForElementsWithWildcardNamespace() {
    // given
    setUpResolvableAxis();
    doReturn(asList(node("node11"), parentNode.getNode())).when(navigator).elementsOf(parentParent);
    axisResolver = new FollowingSiblingAxisResolver(new QName("*", "attr"), true);

    // when
    assertThatThrownBy(
            () ->
                stream(axisResolver.resolveAxis(navigator, parentNode, true).spliterator(), false)
                    .collect(Collectors.toList()))
        .isInstanceOf(XmlBuilderException.class);
  }

  @Test
  @DisplayName("When wildcard local part should throw")
  @SuppressWarnings("ReturnValueIgnored")
  void shouldThrowForElementsWithWildcardLocalPart() {
    // given
    setUpResolvableAxis();
    doReturn(asList(node("node11"), parentNode.getNode())).when(navigator).elementsOf(parentParent);
    axisResolver =
        new FollowingSiblingAxisResolver(new QName("http://www.example.com/my", "*", "my"), true);

    // when
    assertThatThrownBy(
            () ->
                stream(axisResolver.resolveAxis(navigator, parentNode, true).spliterator(), false)
                    .collect(Collectors.toList()))
        .isInstanceOf(XmlBuilderException.class);
  }

  @Test
  @DisplayName("Should throw on append node")
  @SuppressWarnings("ReturnValueIgnored")
  void shouldThrowOnAppendNode() {
    // given
    when(navigator.parentOf(parentNode.getNode())).thenReturn(parentParent);
    doReturn(asList(parentNode.getNode(), node("node11"))).when(navigator).elementsOf(parentParent);
    doThrow(XmlBuilderException.class)
        .when(navigator)
        .appendNext(any(TestNode.class), any(TestNode.class));

    // when
    assertThatThrownBy(
            () ->
                stream(axisResolver.resolveAxis(navigator, parentNode, true).spliterator(), false)
                    .collect(Collectors.toList()))
        .isInstanceOf(XmlBuilderException.class);
  }

  @Test
  @DisplayName("When error should propagate")
  @SuppressWarnings("ReturnValueIgnored")
  void shouldPropagateIfFailedToCreateElement() {
    // given
    when(navigator.parentOf(parentNode.getNode())).thenReturn(parentParent);
    doReturn(asList(parentNode.getNode(), node("node11"))).when(navigator).elementsOf(parentParent);
    when(navigator.createElement(any(TestNode.class), any(QName.class)))
        .thenThrow(XmlBuilderException.class);

    // when
    assertThatThrownBy(
            () ->
                stream(axisResolver.resolveAxis(navigator, parentNode, true).spliterator(), false)
                    .collect(Collectors.toList()))
        .isInstanceOf(XmlBuilderException.class);
  }

  @Test
  void testToString() {
    assertThat(axisResolver).hasToString("following-sibling::" + name);
  }

  @Override
  void setUpResolvableAxis() {
    doReturn(parentParent).when(navigator).parentOf(parentNode.getNode());
    doReturn(asList(node("node11"), node("node"), node(name)))
        .when(navigator)
        .elementsOf(parentParent);
    doReturn(asList(node("node1111"), node("node1112"))).when(navigator).elementsOf(node("node11"));
    doReturn(asList(node("node1211"), node("node1212"))).when(navigator).elementsOf(node(name));
  }
}
