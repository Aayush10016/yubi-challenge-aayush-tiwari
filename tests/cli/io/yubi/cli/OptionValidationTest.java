package io.yubi.cli;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class OptionValidationTest {
  @Test void optionsAreNotSilentlyIgnored(){
    for(String[] args:new String[][]{{"evaluate","--asof","2025-01-01T00:00:00Z"},{"valuate"},{"bench","--seed","99"},{"simulate","--seed","1","--seed","2"},{"evaluate","--input","missing","--seed","99"}})assertEquals(2,Main.execute(args));
  }
}
