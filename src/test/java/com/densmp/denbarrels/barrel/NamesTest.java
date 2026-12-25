package com.densmp.denbarrels.barrel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class NamesTest {
  @Test
  void writesAmountsWithCommas() {
    assertEquals("30", Names.amount(30));
    assertEquals("2,082", Names.amount(2082));
  }

  @Test
  void recognisesLabels() {
    assertTrue(Names.isSummary("2,082x Cinnabar"));
    assertFalse(Names.isSummary("Bob's sword"));
    assertFalse(Names.isSummary("x Cinnabar"));
  }
}
