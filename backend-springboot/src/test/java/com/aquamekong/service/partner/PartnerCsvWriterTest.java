package com.aquamekong.service.partner;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class PartnerCsvWriterTest {

    @Test
    void writesUtf8BomCommaSeparatedAndEscapesSpecialChars() {
        byte[] bytes = PartnerCsvWriter.write(
                List.of("station_name", "province", "avg_value"),
                List.of(
                        Arrays.asList("Trạm Mỹ Tho, Tiền Giang", "Tiền Giang", 2.45),
                        Arrays.asList("=cmd|' /C calc'!A0", "Bến \"Tre\"", null)
                )
        );

        assertThat(bytes[0]).isEqualTo((byte) 0xEF);
        assertThat(bytes[1]).isEqualTo((byte) 0xBB);
        assertThat(bytes[2]).isEqualTo((byte) 0xBF);

        String content = new String(bytes, 3, bytes.length - 3, StandardCharsets.UTF_8);
        assertThat(content).isEqualTo(
                "station_name,province,avg_value\r\n"
                        + "\"Trạm Mỹ Tho, Tiền Giang\",Tiền Giang,2.45\r\n"
                        + "'=cmd|' /C calc'!A0,\"Bến \"\"Tre\"\"\",\r\n"
        );
    }
}
