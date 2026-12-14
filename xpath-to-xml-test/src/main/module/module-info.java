module com.github.simych.xpath.test {
  requires transitive java.xml;
  requires transitive com.github.simych.xpath.core;
  requires transitive org.junit.jupiter.api;
  requires transitive org.junit.jupiter.params;
  requires transitive org.assertj.core;

  exports com.github.simy4.xpath.fixtures;
  exports com.github.simy4.xpath.helpers;
}