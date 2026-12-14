/*
 * Copyright 2018-2021 Alex Simkin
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
package com.github.simy4.xpath
package scala.navigator

import navigator.Node
import xml.{ Attribute => XmlAttribute, Elem }

import javax.xml.namespace.QName

/**
 * Scala XML node contract.
 *
 * @author
 *   Alex Simkin
 * @since 2.0
 */
sealed trait ScalaXmlNode extends Node with Product with Serializable {
  type N
  def parent: Option[ScalaXmlNode]
  @SuppressWarnings(Array("org.wartremover.warts.Var"))
  private[navigator] var node: N
  def elements: Iterable[ScalaXmlNode]
  def attributes: Iterable[ScalaXmlNode]
  override def toString: String = node.toString
}

/**
 * Document root. Hash code doesn't depend on the root element, since it changes as the document is modified.
 */
@SerialVersionUID(1L)
@SuppressWarnings(Array("org.wartremover.warts.Var"))
final case class Root(var node: Elem) extends ScalaXmlNode {
  type N = Elem
  def getName: QName                = new QName(Node.DOCUMENT)
  def getText: String               = node.text
  def parent: None.type             = None
  def elements: Iterable[Element]   = Element(node)(Some(this)) :: Nil
  def attributes: Iterable[Nothing] = Nil

  override def equals(o: Any): Boolean = o match {
    case that: Root => (this eq that) || node == that.node
    case _          => false
  }
  override def hashCode: Int = Node.DOCUMENT.hashCode
}

/**
 * Child element of a root or another element.
 *
 * Index is a hint to the element position in its parent children: siblings inserted or removed through other wrappers
 * shift it, so it is resolved again by element identity before use. Elements are equal when they are at the same
 * position of the same parent. Hash code doesn't depend on position or content, since both change as the document is
 * modified.
 */
@SerialVersionUID(1L)
@SuppressWarnings(Array("org.wartremover.warts.Var", "org.wartremover.warts.DefaultArguments"))
final private[navigator] case class Element(
  private var _node: Elem,
  var index: Int = 0
)(var parent: Option[ScalaXmlNode { type N = Elem }] = None)
    extends ScalaXmlNode {
  type N = Elem
  def getName: QName = {
    val node = _node
    if (null != node.prefix) new QName(node.namespace, node.label, node.prefix)
    else new QName(node.label)
  }
  def getText: String = _node.text
  @SuppressWarnings(Array("org.wartremover.warts.Any"))
  def elements: Iterable[Element] =
    _node.child.view.zipWithIndex.collect { case (e: Elem, i) => Element(e, i)(Some(this)) }
  def attributes: Iterable[Attribute] =
    _node.attributes.view.collect { case a: XmlAttribute => Attribute(a)(Some(this)) }
  private[navigator] def node: Elem = _node
  @SuppressWarnings(Array("org.wartremover.warts.Throw"))
  @throws[XmlBuilderException]("If setting an element to detached node")
  private[navigator] def node_=(elem: Elem): Unit = {
    val parent = this.parent.getOrElse(throw new XmlBuilderException("Unable to set element to detached node"))
    parent match {
      case root: Root => root.node = elem
      case _          =>
        val parentNode = parent.node
        parent.node = parentNode.copy(child = parentNode.child.updated(position, elem))
    }
    _node = elem
  }

  /**
   * Current position of this element in its parent children.
   */
  @SuppressWarnings(Array("org.wartremover.warts.Throw"))
  @throws[XmlBuilderException]("If element is no longer a child of its parent")
  private[navigator] def position: Int = {
    val position = currentIndex
    if (position < 0) throw new XmlBuilderException(s"Element ${_node.toString} is detached from its parent")
    position
  }

  private def currentIndex: Int =
    parent match {
      case Some(_: Root) | None => index
      case Some(parent)         =>
        val children = parent.node.child
        if (index < children.size && (children(index) eq _node)) index
        else {
          val found = children.indexWhere(_ eq _node)
          if (found >= 0) index = found
          found
        }
    }

  override def equals(o: Any): Boolean = o match {
    case that: Element =>
      (this eq that) || (_node.label == that._node.label && parent == that.parent && currentIndex == that.currentIndex)
    case _ => false
  }
  override def hashCode: Int = 31 * parent.hashCode + _node.label.hashCode
}

/**
 * Attribute of an element. Attributes are equal when they have the same key on the same element.
 */
@SerialVersionUID(1L)
@SuppressWarnings(Array("org.wartremover.warts.Var", "org.wartremover.warts.DefaultArguments"))
final private[navigator] case class Attribute(
  private var attr: XmlAttribute
)(var parent: Option[ScalaXmlNode { type N = Elem }] = None)
    extends ScalaXmlNode {
  type N = XmlAttribute
  def getName: QName = {
    val attr = this.attr
    parent match {
      case Some(parent) if attr.isPrefixed => new QName(attr.getNamespace(parent.node), attr.key, attr.pre)
      case _                               => new QName(attr.key)
    }
  }
  def getText: String                       = attr.value.text
  def elements: Iterable[Nothing]           = Nil
  def attributes: Iterable[Nothing]         = Nil
  private[navigator] def node: XmlAttribute = attr
  @SuppressWarnings(Array("org.wartremover.warts.Throw"))
  @throws[XmlBuilderException]("If setting an attribute to detached node")
  private[navigator] def node_=(attr: XmlAttribute): Unit = {
    val parent = this.parent.getOrElse(throw new XmlBuilderException("Unable to set attribute to detached node"))
    parent.node = parent.node % attr
    this.attr = attr
  }

  override def equals(o: Any): Boolean = o match {
    case that: Attribute =>
      (this eq that) || (attr.key == that.attr.key && attr.pre == that.attr.pre && parent == that.parent)
    case _ => false
  }
  override def hashCode: Int = 31 * parent.hashCode + attr.key.hashCode
}
