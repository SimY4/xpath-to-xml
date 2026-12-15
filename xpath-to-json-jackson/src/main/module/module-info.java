module com.github.simych.xpath.jackson {
  requires transitive com.github.simych.xpath.core;
  // users bring either Jackson 2 or Jackson 3
  requires static com.fasterxml.jackson.databind;
  requires static tools.jackson.databind;

  provides com.github.simy4.xpath.spi.NavigatorSpi with
      com.github.simy4.xpath.jackson.spi.JacksonNavigatorSpi,
      com.github.simy4.xpath.jackson.spi.Jackson3NavigatorSpi;
}
