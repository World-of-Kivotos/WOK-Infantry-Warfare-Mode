package com.wok.infantry.stamina;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class FormationBuffsTest {
    private static JsonObject json(String text) { return JsonParser.parseString(text).getAsJsonObject(); }

    @Test void shippedSettingsPreserveBothSkills() {
        var s = FormationBuffs.parse(json("{}"), json("{}"));
        assertEquals(new FormationBuffs.Forest(true, .12, 1.25f, 1, 20), s.forest());
        assertEquals(new FormationBuffs.Mobile(true, .12, 600, 1, 1), s.mobile());
    }

    @Test void partialOverridesDoNotLeakIntoNextLoad() {
        var s = FormationBuffs.parse(json("{'enabled':false,'heal_points':0.5,'heal_interval_ticks':40}"),
                json("{'speed_bonus':0,'duration_ticks':80,'resistance_level':0,'regeneration_level':2}"));
        assertEquals(new FormationBuffs.Forest(false, .12, 1.25f, .5f, 40), s.forest());
        assertEquals(new FormationBuffs.Mobile(true, 0, 80, 0, 2), s.mobile());
        assertEquals(600, FormationBuffs.parse(json("{}"), json("{}")).mobile().duration());
    }

    @Test void rejectBadFieldsTypesAndBounds() {
        for (String value : new String[]{"{'typo':1}", "{'enabled':'false'}", "{'speed_bonus':null}",
                "{'heal_interval_ticks':0}", "{'heal_points':-1}", "{'speed_bonus':1e999}"}) {
            assertThrows(IllegalArgumentException.class, () -> FormationBuffs.parse(json(value), json("{}")));
        }
        for (String value : new String[]{"{'duration_ticks':2.5}", "{'resistance_level':6}",
                "{'regeneration_level':-1}", "{'speed_bonus':'0.12'}"}) {
            assertThrows(IllegalArgumentException.class, () -> FormationBuffs.parse(json("{}"), json(value)));
        }
    }
}
