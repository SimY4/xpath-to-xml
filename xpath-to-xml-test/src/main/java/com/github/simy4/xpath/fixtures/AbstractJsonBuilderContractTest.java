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
import org.assertj.core.api.AbstractObjectAssert;
import org.assertj.core.presentation.StandardRepresentation;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import javax.xml.namespace.NamespaceContext;
import javax.xml.xpath.XPathExpressionException;

import java.util.Objects;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.params.provider.Arguments.arguments;

/**
 * Behaviour every JSON model module has to share. Subclasses bind it to a concrete JSON library.
 *
 * <p>Build fixtures start from an empty object and provide {@code -put}, {@code -put-value} and
 * {@code -remove} documents. Modify fixtures start from an {@code -input} document and provide
 * {@code -put-value} and {@code -remove} documents.
 *
 * @param <J> JSON model type
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
public abstract class AbstractJsonBuilderContractTest<J> {

  private static final String[] BUILD_FIXTURES = {
    "attr", "simple", "special", "position", "siblings"
  };
  private static final String[] MODIFY_FIXTURES = {"json-types", "json-arrays", "json-root-array"};

  /**
   * Fixture document type to load, e.g. {@code json} or {@code yaml}.
   *
   * @return fixture document extension
   */
  protected abstract String fixtureType();

  /**
   * Parses fixture document into JSON model.
   *
   * @param document fixture document text
   * @return parsed JSON model
   */
  protected abstract J parse(String document);

  /**
   * Creates new empty JSON object.
   *
   * @return empty JSON object
   */
  protected abstract J newObject();

  /**
   * Renders JSON model for assertion messages.
   *
   * @param json JSON model
   * @return rendered JSON model
   */
  protected abstract String render(J json);

  /**
   * Structural equality of JSON models.
   *
   * @param actual actual JSON model
   * @param expected expected JSON model
   * @return whether models are structurally equal
   */
  protected boolean jsonEquals(J actual, J expected) {
    return Objects.equals(actual, expected);
  }

  Stream<Arguments> buildFixtures() {
    return fixtures(BUILD_FIXTURES);
  }

  Stream<Arguments> modifyFixtures() {
    return fixtures(MODIFY_FIXTURES);
  }

  private Stream<Arguments> fixtures(String... names) {
    return Stream.of(names)
        .flatMap(
            name ->
                Stream.of(
                    arguments(new FixtureAccessor(name, fixtureType()), null),
                    arguments(
                        new FixtureAccessor(name, fixtureType()), new SimpleNamespaceContext())));
  }

  @ParameterizedTest
  @MethodSource("buildFixtures")
  void shouldBuildJsonFromSetOfXPaths(FixtureAccessor fixture, NamespaceContext namespaceContext)
      throws XPathExpressionException {
    var built =
        new XmlBuilder(namespaceContext)
            .putAll(fixture.getXmlProperties().keySet())
            .build(newObject());

    assertJson(built).isEqualTo(parse(fixture.getPutXml()));
  }

  @ParameterizedTest
  @MethodSource("buildFixtures")
  void shouldBuildJsonFromSetOfXPathsAndSetValues(
      FixtureAccessor fixture, NamespaceContext namespaceContext) throws XPathExpressionException {
    var built =
        new XmlBuilder(namespaceContext).putAll(fixture.getXmlProperties()).build(newObject());

    assertJson(built).isEqualTo(parse(fixture.getPutValueXml()));
  }

  @ParameterizedTest
  @MethodSource("buildFixtures")
  void shouldModifyJsonWhenXPathsAreNotTraversable(
      FixtureAccessor fixture, NamespaceContext namespaceContext) throws XPathExpressionException {
    var built =
        new XmlBuilder(namespaceContext)
            .putAll(fixture.getXmlProperties())
            .build(parse(fixture.getPutXml()));

    assertJson(built).isEqualTo(parse(fixture.getPutValueXml()));
  }

  @ParameterizedTest
  @MethodSource("buildFixtures")
  void shouldNotModifyJsonWhenAllXPathsTraversable(
      FixtureAccessor fixture, NamespaceContext namespaceContext) throws XPathExpressionException {
    var xmlProperties = fixture.getXmlProperties();

    var built =
        new XmlBuilder(namespaceContext)
            .putAll(xmlProperties)
            .build(parse(fixture.getPutValueXml()));
    assertJson(built).isEqualTo(parse(fixture.getPutValueXml()));

    built =
        new XmlBuilder(namespaceContext)
            .putAll(xmlProperties.keySet())
            .build(parse(fixture.getPutValueXml()));
    assertJson(built).isEqualTo(parse(fixture.getPutValueXml()));
  }

  @ParameterizedTest
  @MethodSource("buildFixtures")
  void shouldRemovePathsFromExistingJson(FixtureAccessor fixture, NamespaceContext namespaceContext)
      throws XPathExpressionException {
    var built =
        new XmlBuilder(namespaceContext)
            .removeAll(fixture.getXmlProperties().keySet())
            .build(parse(fixture.getPutValueXml()));

    assertJson(built).isEqualTo(parse(fixture.getRemoveXml()));
  }

  @ParameterizedTest
  @MethodSource("modifyFixtures")
  void shouldSetValuesInExistingJson(FixtureAccessor fixture, NamespaceContext namespaceContext)
      throws XPathExpressionException {
    var built =
        new XmlBuilder(namespaceContext)
            .putAll(fixture.getXmlProperties())
            .build(parse(fixture.getInputXml()));

    assertJson(built).isEqualTo(parse(fixture.getPutValueXml()));
  }

  @ParameterizedTest
  @MethodSource("modifyFixtures")
  void shouldNotModifyExistingJsonWhenAllXPathsTraversable(
      FixtureAccessor fixture, NamespaceContext namespaceContext) throws XPathExpressionException {
    var built =
        new XmlBuilder(namespaceContext)
            .putAll(fixture.getXmlProperties())
            .build(parse(fixture.getPutValueXml()));

    assertJson(built).isEqualTo(parse(fixture.getPutValueXml()));
  }

  @ParameterizedTest
  @MethodSource("modifyFixtures")
  void shouldRemovePathsFromInputJson(FixtureAccessor fixture, NamespaceContext namespaceContext)
      throws XPathExpressionException {
    var built =
        new XmlBuilder(namespaceContext)
            .removeAll(fixture.getXmlProperties().keySet())
            .build(parse(fixture.getInputXml()));

    assertJson(built).isEqualTo(parse(fixture.getRemoveXml()));
  }

  @Test
  void shouldNotMatchArraysOrObjectsAsAttributes() throws XPathExpressionException {
    var json = "{\"p\": {\"tags\": [\"a\"], \"obj\": {\"k\": \"v\"}, \"empty\": {}}}";

    var built = new XmlBuilder().removeAll("/p/@tags", "/p/@obj", "/p/@empty").build(parse(json));

    assertJson(built).isEqualTo(parse(json));
  }

  @Test
  void shouldNotMatchAnonymousArrayItemsByName() throws XPathExpressionException {
    var json = "{\"m\": [[\"a\"], [\"b\"]]}";

    var built = new XmlBuilder().removeAll("/m/m", "/m/@m").build(parse(json));

    assertJson(built).isEqualTo(parse(json));
  }

  @Test
  void shouldMatchPredicateWhenAnyNodeMatches() throws XPathExpressionException {
    var json = "{\"r\": {\"a\": [\"x\", \"y\", 2]}}";

    var built =
        new XmlBuilder()
            .put("/r[a='y']/@found", "yes")
            .put("/r[a>1]/@greater", "yes")
            .build(parse(json));

    assertJson(built)
        .isEqualTo(
            parse("{\"r\": {\"a\": [\"x\", \"y\", 2], \"found\": \"yes\", \"greater\": \"yes\"}}"));
  }

  @Test
  void shouldEvaluateArithmetic() throws XPathExpressionException {
    var built =
        new XmlBuilder()
            .put("/r/x[@v = (1 + 2) * 3 div 2 mod 4]")
            .put("/r/y[a - 1 = 3][-a = -4][a * a div 2 = 8]/@found", "yes")
            .build(parse("{\"r\": {\"y\": {\"a\": 4}}}"));

    assertJson(built)
        .isEqualTo(
            parse("{\"r\": {\"y\": {\"a\": 4, \"found\": \"yes\"}, \"x\": {\"v\": \"0.5\"}}}"));
  }

  @Test
  void shouldReadNullAsEmptyText() throws XPathExpressionException {
    var built =
        new XmlBuilder().put("/p[@v='']/@found", "yes").build(parse("{\"p\": {\"v\": null}}"));

    assertJson(built).isEqualTo(parse("{\"p\": {\"v\": null, \"found\": \"yes\"}}"));
  }

  @Test
  void shouldReadObjectTextAsConcatenatedDescendantScalars() throws XPathExpressionException {
    // single key: object key order is unspecified, array order is not
    var json = "{\"p\": {\"d\": [{\"c\": \"x\"}, [\"y\", 1], \"z\"]}}";

    var built = new XmlBuilder().put("/p[.='xy1z']/@found", "yes").build(parse(json));

    assertJson(built)
        .isEqualTo(
            parse("{\"p\": {\"d\": [{\"c\": \"x\"}, [\"y\", 1], \"z\"], \"found\": \"yes\"}}"));
  }

  @Test
  void shouldNotPromoteArraysBackOnRemove() throws XPathExpressionException {
    var built = new XmlBuilder().remove("/a[2]").build(parse("{\"a\": [\"x\", \"y\"]}"));

    assertJson(built).isEqualTo(parse("{\"a\": [\"x\"]}"));
  }

  @Test
  void shouldSatisfyPrecedingPredicatesOnPositionalPadding() throws XPathExpressionException {
    var builder = new XmlBuilder().put("/a[b='x'][3]");

    var built = builder.build(builder.build(parse("{\"a\": {\"b\": \"x\"}}")));

    assertJson(built).isEqualTo(parse("{\"a\": [{\"b\": \"x\"}, {\"b\": \"x\"}, {\"b\": \"x\"}]}"));
  }

  @Test
  void shouldRemoveAllRepeatedElements() throws XPathExpressionException {
    var built = new XmlBuilder().remove("/a").build(parse("{\"a\": [\"x\", \"y\", \"z\"]}"));

    assertJson(built).isEqualTo(parse("{\"a\": []}"));
  }

  @ParameterizedTest(name = "{0}")
  @ValueSource(strings = {"null", "1", "true", "\"\""})
  void shouldRemoveAllRepeatedEqualValues(String value) throws XPathExpressionException {
    var items = value + ", " + value + ", " + value;

    var built = new XmlBuilder().remove("/a").build(parse("{\"a\": [" + items + "]}"));
    var builtRoot = new XmlBuilder().remove("/*").build(parse("[" + items + "]"));

    assertJson(built).isEqualTo(parse("{\"a\": []}"));
    assertJson(builtRoot).isEqualTo(parse("[]"));
  }

  @Test
  void shouldFailToSetTextOnNonEmptyObject() throws XPathExpressionException {
    var builder = new XmlBuilder().put("/a/b", "x");
    var json = parse("{\"a\": {\"b\": {\"c\": \"1\"}}}");

    assertThatThrownBy(() -> builder.build(json)).isInstanceOf(XmlBuilderException.class);
  }

  @Test
  void shouldFailToCreateAttributeOverExistingObject() throws XPathExpressionException {
    var builder = new XmlBuilder().put("/a/@b", "x");
    var json = parse("{\"a\": {\"b\": {\"c\": \"1\"}}}");

    assertThatThrownBy(() -> builder.build(json)).isInstanceOf(XmlBuilderException.class);
  }

  @Test
  void shouldFailToCreateChildOfScalar() throws XPathExpressionException {
    var builder = new XmlBuilder().put("/a/b");
    var json = parse("{\"a\": \"x\"}");

    assertThatThrownBy(() -> builder.build(json)).isInstanceOf(XmlBuilderException.class);
  }

  @Test
  void shouldFailToCreateNamedChildOfAnonymousArray() throws XPathExpressionException {
    var builder = new XmlBuilder().put("/m[1]/x");
    var json = parse("{\"m\": [[\"a\"]]}");

    assertThatThrownBy(() -> builder.build(json)).isInstanceOf(XmlBuilderException.class);
  }

  @Test
  void shouldFailToCreateNamespacedElement() throws XPathExpressionException {
    var builder = new XmlBuilder(new SimpleNamespaceContext()).put("/my:a");
    var json = newObject();

    assertThatThrownBy(() -> builder.build(json)).isInstanceOf(XmlBuilderException.class);
  }

  @Test
  void shouldFailToCreateNamespacedAttribute() throws XPathExpressionException {
    var builder = new XmlBuilder(new SimpleNamespaceContext()).put("/a/@my:b", "x");
    var json = newObject();

    assertThatThrownBy(() -> builder.build(json)).isInstanceOf(XmlBuilderException.class);
  }

  @Test
  void shouldFailToRemoveRoot() throws XPathExpressionException {
    var builder = new XmlBuilder().remove("/");
    var json = parse("{\"a\": \"x\"}");

    assertThatThrownBy(() -> builder.build(json)).isInstanceOf(XmlBuilderException.class);
  }

  /**
   * Starts assertion on JSON model using {@link #jsonEquals} and {@link #render}.
   *
   * @param actual actual JSON model
   * @return assertion
   */
  protected final AbstractObjectAssert<?, J> assertJson(J actual) {
    return assertThat(actual)
        .usingEquals(this::jsonEquals)
        .withRepresentation(
            new StandardRepresentation() {
              @Override
              @SuppressWarnings("unchecked")
              protected String fallbackToStringOf(Object object) {
                try {
                  return render((J) object);
                } catch (ClassCastException e) {
                  return super.fallbackToStringOf(object);
                }
              }
            });
  }
}
