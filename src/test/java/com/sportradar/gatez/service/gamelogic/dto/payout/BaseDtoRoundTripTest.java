package com.sportradar.gatez.service.gamelogic.dto.payout;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.sportradar.gatez.service.gamelogic.dto.SlotGameDto;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Gating test for removing the custom {@code BaseDtoDeserializer}: proves that the
 * {@code @JsonTypeInfo}/{@code @JsonSubTypes} annotation path on {@link BaseDto} round-trips every
 * one of the nine concrete subtypes through an annotation-only mapper (no custom deserializer
 * registered). The custom deserializer sniffed fields, covered only five subtypes, and silently
 * produced a bare {@code BaseDto} for the other four — this test is the safety net that lets us
 * delete it.
 *
 * <p>The polymorphism is exercised through {@code SlotGameDto.payoutData} ({@code List<BaseDto>}),
 * which is the real production shape read back by {@code SpinResultLogger}.
 */
class BaseDtoRoundTripTest {

    /** Mirrors the production mapper settings in JacksonConfig MINUS the custom deserializer module. */
    private static ObjectMapper annotationOnlyMapper() {
        ObjectMapper mapper = new ObjectMapper();
        mapper.configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
        mapper.configure(SerializationFeature.FAIL_ON_EMPTY_BEANS, false);
        mapper.setSerializationInclusion(JsonInclude.Include.NON_ABSENT);
        mapper.findAndRegisterModules();
        return mapper;
    }

    @Test
    void everyPayoutSubtypeRoundTripsToItsConcreteClassViaAnnotations() throws Exception {
        ObjectMapper mapper = annotationOnlyMapper();

        List<BaseDto> payload = List.of(
                new SlotContactDto(),
                new SlotContactsDto(),
                new SlotExplodeFallDto(),
                new SlotMultiplierSpawnDto(),
                new SlotHeldMultiplierDto(),
                new SlotSphereMultiplierBonusDto(),
                new SlotScatterSpawnDto(),
                new SlotFreeSpinsAwardDto(),
                new SlotGameDto()            // the "slot_game" subtype, nested
        );

        SlotGameDto container = new SlotGameDto();
        container.setPayoutData(new java.util.ArrayList<>(payload));

        String json = mapper.writeValueAsString(container);

        // Serialization must stamp the discriminator the frontend and deserialization both rely on.
        assertThat(json).contains("\"type\"");

        SlotGameDto back = mapper.readValue(json, SlotGameDto.class);

        assertThat(back.getPayoutData())
                .hasSize(payload.size())
                .extracting(BaseDto::getClass)
                .containsExactly(
                        SlotContactDto.class,
                        SlotContactsDto.class,
                        SlotExplodeFallDto.class,
                        SlotMultiplierSpawnDto.class,
                        SlotHeldMultiplierDto.class,
                        SlotSphereMultiplierBonusDto.class,
                        SlotScatterSpawnDto.class,
                        SlotFreeSpinsAwardDto.class,
                        SlotGameDto.class);
    }

    @Test
    void topLevelBaseDtoReferenceDeserializesToConcreteType() throws Exception {
        ObjectMapper mapper = annotationOnlyMapper();

        String json = mapper.writeValueAsString(new SlotExplodeFallDto());
        BaseDto back = mapper.readValue(json, BaseDto.class);

        assertThat(back).isInstanceOf(SlotExplodeFallDto.class);
    }
}
