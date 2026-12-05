package com.sportradar.gatez.service.gamelogic.dto.payout;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import com.sportradar.gatez.service.gamelogic.dto.SlotGameDto;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;
import lombok.experimental.Accessors;

import java.io.Serial;
import java.io.Serializable;

@Getter
@Setter
@Accessors(chain = true)
@EqualsAndHashCode
@JsonTypeInfo(
        use = JsonTypeInfo.Id.NAME,
        include = JsonTypeInfo.As.PROPERTY,
        property = "type",
        visible = false,
        defaultImpl = SlotContactsDto.class
)
@JsonSubTypes({
        @JsonSubTypes.Type(value = SlotContactDto.class, name = "contact"),
        @JsonSubTypes.Type(value = SlotContactsDto.class, name = "contacts"),
        @JsonSubTypes.Type(value = SlotExplodeFallDto.class, name = "explode_fall"),
        @JsonSubTypes.Type(value = SlotMultiplierSpawnDto.class, name = "multiplier_spawn"),
        @JsonSubTypes.Type(value = SlotHeldMultiplierDto.class, name = "held_multipliers"),
        @JsonSubTypes.Type(value = SlotSphereMultiplierBonusDto.class, name = "sphere_multiplier_bonus"),
        @JsonSubTypes.Type(value = SlotScatterSpawnDto.class, name = "scatter_spawn"),
        @JsonSubTypes.Type(value = SlotFreeSpinsAwardDto.class, name = "free_spins_award"),
        @JsonSubTypes.Type(value = SlotGameDto.class, name = "slot_game")
})
@ToString
public class BaseDto implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    protected Double winAmount;

    public BaseDto() {
        this.winAmount = 0.0d;
    }
}
