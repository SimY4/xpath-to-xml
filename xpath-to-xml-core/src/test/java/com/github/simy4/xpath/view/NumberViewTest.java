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
package com.github.simy4.xpath.view;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.params.provider.Arguments.arguments;

class NumberViewTest {

  static Stream<Arguments> numbers() {
    return Stream.of(
        arguments(10.0, "10"),
        arguments(-2.0, "-2"),
        arguments(0.0, "0"),
        arguments(-0.0, "0"),
        arguments(2.5, "2.5"),
        arguments(1e21, "1000000000000000000000"),
        arguments(1e-7, "0.0000001"),
        arguments(Double.NaN, "NaN"),
        arguments(Double.POSITIVE_INFINITY, "Infinity"),
        arguments(Double.NEGATIVE_INFINITY, "-Infinity"));
  }

  @ParameterizedTest(name = "{0} should be {1}")
  @MethodSource("numbers")
  void shouldConvertNumberToXPathString(double number, String string) {
    assertThat(new NumberView<>(number)).hasToString(string);
  }

  static Stream<Arguments> booleans() {
    return Stream.of(
        arguments(1.0, true),
        arguments(-2.5, true),
        arguments(Double.POSITIVE_INFINITY, true),
        arguments(0.0, false),
        arguments(-0.0, false),
        arguments(Double.NaN, false));
  }

  @ParameterizedTest(name = "{0} should be {1}")
  @MethodSource("booleans")
  void shouldConvertNumberToXPathBoolean(double number, boolean bool) {
    assertThat(new NumberView<>(number).toBoolean()).isEqualTo(bool);
  }
}
