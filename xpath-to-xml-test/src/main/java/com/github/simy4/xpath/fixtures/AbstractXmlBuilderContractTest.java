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
package com.github.simy4.xpath.fixtures;

import com.github.simy4.xpath.XmlBuilder;
import com.github.simy4.xpath.XmlBuilderException;
import com.github.simy4.xpath.helpers.SimpleNamespaceContext;
import org.assertj.core.api.AbstractStringAssert;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;

import javax.xml.XMLConstants;
import javax.xml.namespace.NamespaceContext;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import javax.xml.xpath.XPathExpressionException;

import java.io.IOException;
import java.io.StringReader;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.junit.jupiter.params.provider.Arguments.arguments;

/**
 * Behaviour every XML model module has to share. Subclasses bind it to a concrete XML library.
 *
 * <p>Build fixtures start from an empty document and provide {@code -put}, {@code -put-value} and
 * {@code -remove} documents. Modify fixtures start from an {@code -input} document and provide
 * {@code -put-value} and {@code -remove} documents.
 *
 * <p>Documents are compared by structure: attribute order, namespace declarations, empty element
 * form and whitespace-only text are ignored; element and attribute names, text, comments and
 * processing instructions are not.
 *
 * @param <D> XML model type
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
public abstract class AbstractXmlBuilderContractTest<D> {

  private static final String MY_NS = "http://www.example.com/my";
  private static final String[] BUILD_FIXTURES = {
    "attr", "simple", "special", "position", "siblings"
  };
  private static final String[] NAMESPACED_BUILD_FIXTURES = {"ns-simple"};
  private static final String[] MODIFY_FIXTURES = {"xml-content"};

  /**
   * Parses fixture document into XML model.
   *
   * @param xml fixture document text
   * @return parsed XML model
   */
  protected abstract D parse(String xml);

  /**
   * Creates document to build fixtures from. Models that can hold a document without a root element
   * return an empty document, others parse given root element.
   *
   * @param rootElement root-only document, e.g. {@code <breakfast_menu/>}
   * @return new document
   * @see #supportsEmptyDocument()
   */
  protected abstract D newDocument(String rootElement);

  /**
   * Serializes XML model to text.
   *
   * @param xml XML model
   * @return XML text
   */
  protected abstract String serialize(D xml);

  /**
   * Whether XML model can hold a document without root element.
   *
   * @return {@code true} if root element can be removed and created again
   */
  protected boolean supportsEmptyDocument() {
    return true;
  }

  /**
   * Whether XML model is namespace aware.
   *
   * @return {@code true} if namespaced fixtures should run
   */
  protected boolean namespaceAware() {
    return true;
  }

  Stream<Arguments> buildFixtures() {
    var fixtures = fixtures(BUILD_FIXTURES);
    if (namespaceAware()) {
      fixtures =
          Stream.concat(
              fixtures,
              Stream.of(NAMESPACED_BUILD_FIXTURES)
                  .map(name -> arguments(new FixtureAccessor(name), new SimpleNamespaceContext())));
    }
    return fixtures;
  }

  Stream<Arguments> modifyFixtures() {
    return fixtures(MODIFY_FIXTURES);
  }

  private static Stream<Arguments> fixtures(String... names) {
    return Stream.of(names)
        .flatMap(
            name ->
                Stream.of(
                    arguments(new FixtureAccessor(name), null),
                    arguments(new FixtureAccessor(name), new SimpleNamespaceContext())));
  }

  @ParameterizedTest
  @MethodSource("buildFixtures")
  void shouldBuildDocumentFromSetOfXPaths(
      FixtureAccessor fixture, NamespaceContext namespaceContext) throws XPathExpressionException {
    var built =
        new XmlBuilder(namespaceContext)
            .putAll(fixture.getXmlProperties().keySet())
            .build(newDocument(rootElementOf(fixture.getPutXml())));

    assertXml(built).isEqualTo(canonical(fixture.getPutXml()));
  }

  @ParameterizedTest
  @MethodSource("buildFixtures")
  void shouldBuildDocumentFromSetOfXPathsAndSetValues(
      FixtureAccessor fixture, NamespaceContext namespaceContext) throws XPathExpressionException {
    var built =
        new XmlBuilder(namespaceContext)
            .putAll(fixture.getXmlProperties())
            .build(newDocument(rootElementOf(fixture.getPutValueXml())));

    assertXml(built).isEqualTo(canonical(fixture.getPutValueXml()));
  }

  @ParameterizedTest
  @MethodSource("buildFixtures")
  void shouldModifyDocumentWhenXPathsAreNotTraversable(
      FixtureAccessor fixture, NamespaceContext namespaceContext) throws XPathExpressionException {
    var built =
        new XmlBuilder(namespaceContext)
            .putAll(fixture.getXmlProperties())
            .build(parse(fixture.getPutXml()));

    assertXml(built).isEqualTo(canonical(fixture.getPutValueXml()));
  }

  @ParameterizedTest
  @MethodSource("buildFixtures")
  void shouldNotModifyDocumentWhenAllXPathsTraversable(
      FixtureAccessor fixture, NamespaceContext namespaceContext) throws XPathExpressionException {
    var xmlProperties = fixture.getXmlProperties();

    var built =
        new XmlBuilder(namespaceContext)
            .putAll(xmlProperties)
            .build(parse(fixture.getPutValueXml()));
    assertXml(built).isEqualTo(canonical(fixture.getPutValueXml()));

    built =
        new XmlBuilder(namespaceContext)
            .putAll(xmlProperties.keySet())
            .build(parse(fixture.getPutValueXml()));
    assertXml(built).isEqualTo(canonical(fixture.getPutValueXml()));
  }

  @ParameterizedTest
  @MethodSource("buildFixtures")
  void shouldRemovePathsFromExistingDocument(
      FixtureAccessor fixture, NamespaceContext namespaceContext) throws XPathExpressionException {
    var built =
        new XmlBuilder(namespaceContext)
            .removeAll(fixture.getXmlProperties().keySet())
            .build(parse(fixture.getPutValueXml()));

    assertXml(built).isEqualTo(canonical(fixture.getRemoveXml()));
  }

  @ParameterizedTest
  @MethodSource("modifyFixtures")
  void shouldSetValuesInExistingDocument(FixtureAccessor fixture, NamespaceContext namespaceContext)
      throws XPathExpressionException {
    var built =
        new XmlBuilder(namespaceContext)
            .putAll(fixture.getXmlProperties())
            .build(parse(fixture.getInputXml()));

    assertXml(built).isEqualTo(canonical(fixture.getPutValueXml()));
  }

  @ParameterizedTest
  @MethodSource("modifyFixtures")
  void shouldNotModifyExistingDocumentWhenAllXPathsTraversable(
      FixtureAccessor fixture, NamespaceContext namespaceContext) throws XPathExpressionException {
    var built =
        new XmlBuilder(namespaceContext)
            .putAll(fixture.getXmlProperties())
            .build(parse(fixture.getPutValueXml()));

    assertXml(built).isEqualTo(canonical(fixture.getPutValueXml()));
  }

  @ParameterizedTest
  @MethodSource("modifyFixtures")
  void shouldRemovePathsFromInputDocument(
      FixtureAccessor fixture, NamespaceContext namespaceContext) throws XPathExpressionException {
    var built =
        new XmlBuilder(namespaceContext)
            .removeAll(fixture.getXmlProperties().keySet())
            .build(parse(fixture.getInputXml()));

    assertXml(built).isEqualTo(canonical(fixture.getRemoveXml()));
  }

  @Test
  void shouldReadElementTextAsConcatenatedDescendantText() throws XPathExpressionException {
    var built =
        new XmlBuilder()
            .put("/p[.='xyz']/@found", "yes")
            .put("/p/d[.='xy']/@found", "yes")
            .build(parse("<p><d><c>x</c>y</d>z</p>"));

    assertXml(built).isEqualTo(canonical("<p found=\"yes\"><d found=\"yes\"><c>x</c>y</d>z</p>"));
  }

  @Test
  void shouldMatchPredicateWhenAnyNodeMatches() throws XPathExpressionException {
    var built =
        new XmlBuilder()
            .put("/r[a='y']/@found", "yes")
            .put("/r[a>1]/@greater", "yes")
            .build(parse("<r><a>x</a><a>y</a><a>2</a></r>"));

    assertXml(built)
        .isEqualTo(canonical("<r found=\"yes\" greater=\"yes\"><a>x</a><a>y</a><a>2</a></r>"));
  }

  @Test
  void shouldWriteNumbersAsXPathStrings() throws XPathExpressionException {
    var built = new XmlBuilder().put("/r/x[a=10][b=2.5][c=-0]").build(parse("<r/>"));

    assertXml(built).isEqualTo(canonical("<r><x><a>10</a><b>2.5</b><c>0</c></x></r>"));
  }

  @Test
  void shouldEvaluateArithmetic() throws XPathExpressionException {
    var built =
        new XmlBuilder()
            .put("/r/x[@v = (1 + 2) * 3 div 2 mod 4]")
            .put("/r/y[a - 1 = 3][-a = -4][a * a div 2 = 8]/@found", "yes")
            .build(parse("<r><y><a>4</a></y></r>"));

    assertXml(built).isEqualTo(canonical("<r><y found=\"yes\"><a>4</a></y><x v=\"0.5\"/></r>"));
  }

  @Test
  void shouldReadEmptyElementAsEmptyText() throws XPathExpressionException {
    var built = new XmlBuilder().put("/p[v='']/@found", "yes").build(parse("<p><v/></p>"));

    assertXml(built).isEqualTo(canonical("<p found=\"yes\"><v/></p>"));
  }

  @Test
  void shouldReplaceAllContentWhenSettingElementText() throws XPathExpressionException {
    var built = new XmlBuilder().put("/a", "x").build(parse("<a>1<b>2</b><!--c-->3</a>"));

    assertXml(built).isEqualTo(canonical("<a>x</a>"));
  }

  @Test
  void shouldRemoveSelectedRepeatedElement() throws XPathExpressionException {
    var built = new XmlBuilder().remove("/r/a[2]").build(parse("<r><a>x</a><a>y</a><a>z</a></r>"));

    assertXml(built).isEqualTo(canonical("<r><a>x</a><a>z</a></r>"));
  }

  @Test
  void shouldRemoveAllRepeatedElements() throws XPathExpressionException {
    var built = new XmlBuilder().remove("/r/a").build(parse("<r><a>x</a><b/><a>y</a><a>z</a></r>"));

    assertXml(built).isEqualTo(canonical("<r><b/></r>"));
  }

  @Test
  void shouldRemoveEqualNodesOfDifferentParents() throws XPathExpressionException {
    var built =
        new XmlBuilder()
            .remove("/r/*/x")
            .remove("/r/*/@id")
            .build(parse("<r><a id=\"1\"><x/></a><b id=\"1\"><x/></b></r>"));

    assertXml(built).isEqualTo(canonical("<r><a/><b/></r>"));
  }

  @Test
  void shouldInsertSiblingsNextToContextElement() throws XPathExpressionException {
    var built =
        new XmlBuilder()
            .put("/r/c/preceding-sibling::b")
            .put("/r/c/following-sibling::d")
            .build(parse("<r>\n  <a/>\n  <c/>\n  <!-- e -->\n  <e/>\n</r>"));

    assertXml(built).isEqualTo(canonical("<r><a/><b/><c/><d/><!-- e --><e/></r>"));
  }

  @Test
  void shouldCountPrecedingSiblingsFromNearest() throws XPathExpressionException {
    var built =
        new XmlBuilder()
            .remove("/r/c/preceding-sibling::a[1]")
            .build(parse("<r><a id=\"1\"/><a id=\"2\"/><c/></r>"));

    assertXml(built).isEqualTo(canonical("<r><a id=\"1\"/><c/></r>"));
  }

  @Test
  void shouldCreatePositionalFollowingSiblingAfterExistingOnes() throws XPathExpressionException {
    var built =
        new XmlBuilder()
            .put("/r/c/following-sibling::d[2]", "x")
            .build(parse("<r><c/><d/><e/></r>"));

    assertXml(built).isEqualTo(canonical("<r><c/><d/><d>x</d><e/></r>"));
  }

  @Test
  void shouldCreatePositionalPrecedingSiblingFartherThanExistingOnes()
      throws XPathExpressionException {
    var built =
        new XmlBuilder().put("/r/c/preceding-sibling::b[3]", "x").build(parse("<r><b/><c/></r>"));

    assertXml(built).isEqualTo(canonical("<r><b>x</b><b/><b/><c/></r>"));
  }

  @Test
  void shouldSatisfyPrecedingPredicatesOnPositionalPadding() throws XPathExpressionException {
    var builder = new XmlBuilder().put("/r/a[@type='x'][3]");

    var built = builder.build(builder.build(parse("<r><a type=\"x\"/></r>")));

    assertXml(built).isEqualTo(canonical("<r><a type=\"x\"/><a type=\"x\"/><a type=\"x\"/></r>"));
  }

  @Test
  void shouldNotFindSiblingsOfAttribute() throws XPathExpressionException {
    var xml = "<r id=\"1\"><a/><b/></r>";

    var built =
        new XmlBuilder()
            .remove("/r/@id/preceding-sibling::*")
            .remove("/r/@id/following-sibling::*")
            .build(parse(xml));

    assertXml(built).isEqualTo(canonical(xml));
  }

  @Test
  void shouldNotMatchNamespaceDeclarationsAsAttributes() throws XPathExpressionException {
    var xml = "<root a=\"1\" xmlns:my=\"" + MY_NS + "\"><child/></root>";

    var built = new XmlBuilder().remove("/root/child[../@*='" + MY_NS + "']").build(parse(xml));

    assertXml(built).isEqualTo(canonical(xml));
  }

  @Test
  void shouldKeepNamespaceDeclarationsWhenRemovingAllAttributes() throws XPathExpressionException {
    var xml = "<root xmlns:my=\"" + MY_NS + "\" a=\"1\"><my:child/></root>";

    var built = new XmlBuilder().remove("/root/@*").build(parse(xml));

    assertXml(built).isEqualTo(canonical("<root xmlns:my=\"" + MY_NS + "\"><my:child/></root>"));
  }

  @Test
  void shouldMatchNamespacedElementsWithWildcard() throws XPathExpressionException {
    assumeTrue(namespaceAware(), "namespace aware model");
    var xml = "<root xmlns:my=\"" + MY_NS + "\"><my:child/><child/></root>";

    var built = new XmlBuilder().remove("/root/*").build(parse(xml));

    assertXml(built).isEqualTo(canonical("<root/>"));
  }

  @Test
  void shouldCreateNamespacedElementsAndAttributes() throws XPathExpressionException {
    assumeTrue(namespaceAware(), "namespace aware model");
    var xml = "<my:root xmlns:my=\"" + MY_NS + "\"/>";

    var built =
        new XmlBuilder(new SimpleNamespaceContext())
            .put("/my:root/@my:attr", "a")
            .put("/my:root/my:child/@my:attr", "b")
            .build(parse(xml));

    assertXml(built)
        .isEqualTo(
            canonical(
                "<my:root xmlns:my=\""
                    + MY_NS
                    + "\" my:attr=\"a\"><my:child my:attr=\"b\"/></my:root>"));
  }

  @Test
  void shouldRecreateRemovedRootElement() throws XPathExpressionException {
    var builder = new XmlBuilder().remove("/a").put("/b");
    var xml = parse("<a><c/></a>");

    if (supportsEmptyDocument()) {
      assertXml(builder.build(xml)).isEqualTo(canonical("<b/>"));
    } else {
      assertThatThrownBy(() -> builder.build(xml)).isInstanceOf(XmlBuilderException.class);
    }
  }

  @Test
  void shouldFailToCreateSecondRootElement() throws XPathExpressionException {
    var builder = new XmlBuilder().put("/b");
    var xml = parse("<a/>");

    assertThatThrownBy(() -> builder.build(xml)).isInstanceOf(XmlBuilderException.class);
  }

  @Test
  void shouldFailToCreateFollowingSiblingOfRootElement() throws XPathExpressionException {
    var builder = new XmlBuilder().put("/a/following-sibling::b");
    var xml = parse("<a/>");

    assertThatThrownBy(() -> builder.build(xml)).isInstanceOf(XmlBuilderException.class);
  }

  @Test
  void shouldFailToCreatePrecedingSiblingOfRootElement() throws XPathExpressionException {
    var builder = new XmlBuilder().put("/a/preceding-sibling::b");
    var xml = parse("<a/>");

    assertThatThrownBy(() -> builder.build(xml)).isInstanceOf(XmlBuilderException.class);
  }

  @Test
  void shouldFailToSetTextOnDocument() throws XPathExpressionException {
    var builder = new XmlBuilder().put("/", "x");
    var xml = parse("<a/>");

    assertThatThrownBy(() -> builder.build(xml)).isInstanceOf(XmlBuilderException.class);
  }

  @Test
  void shouldFailToCreateAttributeOfDocument() throws XPathExpressionException {
    var builder = new XmlBuilder().put("/@x", "y");
    var xml = parse("<a/>");

    assertThatThrownBy(() -> builder.build(xml)).isInstanceOf(XmlBuilderException.class);
  }

  @Test
  void shouldFailToRemoveDocument() throws XPathExpressionException {
    var builder = new XmlBuilder().remove("/");
    var xml = parse("<a/>");

    assertThatThrownBy(() -> builder.build(xml)).isInstanceOf(XmlBuilderException.class);
  }

  /**
   * Starts assertion on canonical form of XML model.
   *
   * @param actual actual XML model
   * @return assertion
   * @see #canonical(String)
   */
  protected final AbstractStringAssert<?> assertXml(D actual) {
    return assertThat(canonical(serialize(actual)));
  }

  /**
   * Canonical form of XML text used for structural comparison: one node per line, attributes sorted
   * by name, namespace declarations and whitespace-only text dropped.
   *
   * @param xml XML text
   * @return canonical XML text
   */
  protected static String canonical(String xml) {
    var result = new StringBuilder();
    for (var child : children(parseDom(xml))) {
      canonical(child, 0, result);
    }
    return result.toString();
  }

  private static void canonical(Node node, int depth, StringBuilder out) {
    out.append("  ".repeat(depth));
    switch (node.getNodeType()) {
      case Node.ELEMENT_NODE:
        var children = children(node);
        out.append('<').append(node.getNodeName()).append(attributes((Element) node));
        if (children.isEmpty()) {
          out.append("/>\n");
        } else if (1 == children.size() && Node.TEXT_NODE == children.get(0).getNodeType()) {
          out.append('>')
              .append(escape(children.get(0).getNodeValue()))
              .append("</")
              .append(node.getNodeName())
              .append(">\n");
        } else {
          out.append(">\n");
          for (var child : children) {
            canonical(child, depth + 1, out);
          }
          out.append("  ".repeat(depth)).append("</").append(node.getNodeName()).append(">\n");
        }
        break;
      case Node.TEXT_NODE:
        out.append(escape(node.getNodeValue())).append('\n');
        break;
      case Node.COMMENT_NODE:
        out.append("<!--").append(node.getNodeValue()).append("-->\n");
        break;
      case Node.PROCESSING_INSTRUCTION_NODE:
        out.append("<?").append(node.getNodeName()).append(' ');
        out.append(node.getNodeValue()).append("?>\n");
        break;
      default:
        throw new IllegalArgumentException("Unexpected node " + node);
    }
  }

  private static List<Node> children(Node parent) {
    var children = new ArrayList<Node>();
    for (var child = parent.getFirstChild(); null != child; child = child.getNextSibling()) {
      if (Node.TEXT_NODE != child.getNodeType() || !child.getNodeValue().isBlank()) {
        children.add(child);
      }
    }
    return children;
  }

  private static String attributes(Element element) {
    var attributes = element.getAttributes();
    var result = new StringBuilder();
    Stream.iterate(0, i -> i < attributes.getLength(), i -> i + 1)
        .map(attributes::item)
        .filter(attr -> !XMLConstants.XMLNS_ATTRIBUTE_NS_URI.equals(attr.getNamespaceURI()))
        .sorted(Comparator.comparing(Node::getNodeName))
        .forEach(
            attr ->
                result
                    .append(' ')
                    .append(attr.getNodeName())
                    .append("=\"")
                    .append(escape(attr.getNodeValue()).replace("\"", "&quot;"))
                    .append('"'));
    return result.toString();
  }

  private static String escape(String text) {
    return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
  }

  private static String rootElementOf(String xml) {
    var root = parseDom(xml).getDocumentElement();
    var namespace = root.getNamespaceURI();
    if (null == namespace) {
      return "<" + root.getNodeName() + "/>";
    }
    var prefix = root.getPrefix();
    return "<"
        + root.getNodeName()
        + " xmlns"
        + (null == prefix ? "" : ":" + prefix)
        + "=\""
        + namespace
        + "\"/>";
  }

  private static org.w3c.dom.Document parseDom(String xml) {
    try {
      var factory = DocumentBuilderFactory.newInstance();
      factory.setNamespaceAware(true);
      factory.setCoalescing(true);
      var document = factory.newDocumentBuilder().parse(new InputSource(new StringReader(xml)));
      document.normalizeDocument();
      return document;
    } catch (ParserConfigurationException | SAXException e) {
      throw new IllegalArgumentException("Unable to parse XML:\n" + xml, e);
    } catch (IOException ioe) {
      throw new UncheckedIOException(ioe);
    }
  }
}
