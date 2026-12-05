package com.sportradar.gatez.config;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.deser.std.StdDeserializer;
import com.sportradar.gatez.service.gamelogic.dto.SlotGameDto;
import com.sportradar.gatez.service.gamelogic.dto.payout.BaseDto;
import com.sportradar.gatez.service.gamelogic.dto.payout.SlotContactsDto;
import com.sportradar.gatez.service.gamelogic.dto.payout.SlotExplodeFallDto;
import com.sportradar.gatez.service.gamelogic.dto.payout.SlotFreeSpinsAwardDto;
import com.sportradar.gatez.service.gamelogic.dto.payout.SlotScatterSpawnDto;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.io.IOException;

@Slf4j
@Component
public class BaseDtoDeserializer extends StdDeserializer<BaseDto> {

    public BaseDtoDeserializer() {
        this(null);
    }

    public BaseDtoDeserializer(Class<?> vc) {
        super(vc);
    }

    @Override
    public BaseDto deserialize(JsonParser jp, DeserializationContext context) throws IOException {
        JsonNode node = jp.getCodec().readTree(jp);

        log.debug("Deserializing BaseDto node with fields: {}", node.fieldNames());

        ObjectMapper mapper = (ObjectMapper) jp.getCodec();

        if (node.has("contacts")) {
            return mapper.treeToValue(node, SlotContactsDto.class);
        } else if (node.has("holdReels") && node.has("explodeReels")) {
            return mapper.treeToValue(node, SlotExplodeFallDto.class);
        } else if (node.has("triggerType") && node.has("awardedSpins")) {
            return mapper.treeToValue(node, SlotFreeSpinsAwardDto.class);
        } else if (node.has("scatterSymbolId") && node.has("newlyLandedOnScreen")) {
            return mapper.treeToValue(node, SlotScatterSpawnDto.class);
        } else if (node.has("grid") && node.has("reelStopPositions")) {
            return mapper.treeToValue(node, SlotGameDto.class);
        }

        log.warn("Could not determine concrete type for BaseDto, using default");
        BaseDto baseDto = new BaseDto();

        if (node.has("winAmount")) {
            baseDto.setWinAmount(node.get("winAmount").asDouble());
        }

        return baseDto;
    }
}
