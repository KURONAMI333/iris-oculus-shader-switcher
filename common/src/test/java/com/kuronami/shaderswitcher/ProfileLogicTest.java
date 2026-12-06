package com.kuronami.shaderswitcher;

import com.kuronami.shaderswitcher.core.ProfileLogic;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ProfileLogicTest {
    @Test
    void rotatesThroughProfilesThenOff() {
        List<String> names = List.of("A", "B", "C");
        assertEquals("B", ProfileLogic.nextInRotation(names, "A"));
        assertEquals("C", ProfileLogic.nextInRotation(names, "B"));
        assertEquals("OFF", ProfileLogic.nextInRotation(names, "C"));
        assertEquals("A", ProfileLogic.nextInRotation(names, "OFF"));
    }

    @Test
    void unknownCurrentStartsAtFirstProfile() {
        List<String> names = List.of("A", "B");
        assertEquals("A", ProfileLogic.nextInRotation(names, null));
        assertEquals("A", ProfileLogic.nextInRotation(names, "ManualPack"));
    }

    @Test
    void emptyRotationYieldsOff() {
        assertEquals("OFF", ProfileLogic.nextInRotation(List.of(), "A"));
        assertEquals("OFF", ProfileLogic.nextInRotation(List.of(), null));
    }

    @Test
    void uniqueNameAppendsSequence() {
        assertEquals("Pack", ProfileLogic.uniqueName("Pack", List.of("Other")));
        assertEquals("Pack (2)", ProfileLogic.uniqueName("Pack", List.of("Pack")));
        assertEquals("Pack (3)", ProfileLogic.uniqueName("Pack", List.of("Pack", "Pack (2)")));
        assertEquals("Pack (2)", ProfileLogic.uniqueName("Pack", List.of("Pack", "Pack (3)")));
    }
}
