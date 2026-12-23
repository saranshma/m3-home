package com.gathin.tvhome.m3;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.gathin.tvhome.R;

import org.junit.Test;

import java.util.List;

/** The weather by the clock: what is asked for, and how the answer is read. */
public class M3WeatherTest {
    @Test
    public void readsTheAnswer() throws Exception {
        assertEquals("12.2|3|0", M3Weather.current("{\"current\":{\"temperature_2m\":12.2,\"weather_code\":3,\"is_day\":0}}"));
    }

    @Test
    public void readsTowns() throws Exception {
        List<M3Weather.Place> l = M3Weather.places("{\"results\":[{\"name\":\"London\",\"latitude\":42.98339,"
                + "\"longitude\":-81.23304,\"admin1\":\"Ontario\",\"country\":\"Canada\"},{\"name\":\"X\",\"latitude\":1,\"longitude\":2}]}");
        assertEquals("Ontario, Canada", l.get(0).where);
        assertEquals("", l.get(1).where);
        assertTrue(M3Weather.places("{\"generationtime_ms\":0.1}").isEmpty());
    }

    @Test
    public void sendsAboutAKilometre() {
        assertEquals("latitude=42.98&longitude=-81.23", M3Weather.position(42.98339, -81.23304));
    }

    @Test
    public void degrees() {
        assertEquals("12°", M3Weather.degrees(12.2, false));
        assertEquals("54°", M3Weather.degrees(12.2, true));
        assertEquals("0°", M3Weather.degrees(-.4, false));
    }

    @Test
    public void signs() {
        assertEquals(R.drawable.m3_wx_moon, M3Weather.icon(0, false));
        assertEquals(R.drawable.m3_wx_partly, M3Weather.icon(2, true));
        assertEquals(R.drawable.m3_wx_cloud, M3Weather.icon(3, true));
        assertEquals(R.drawable.m3_wx_rain, M3Weather.icon(80, true));
        assertEquals(R.drawable.m3_wx_snow, M3Weather.icon(86, true));
        assertEquals(R.drawable.m3_wx_thunder, M3Weather.icon(95, true));
    }
}
