package com.sportradar.gatez.service.gamelogic.dto.payout;

import com.fasterxml.jackson.annotation.JsonTypeName;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;
import lombok.experimental.Accessors;

@Getter
@Setter
@Accessors(chain = true)
@ToString(callSuper = true)
@JsonTypeName("sphere_multiplier_bonus")
public class SlotSphereMultiplierBonusDto extends BaseDto {

    private Integer bonusId = 1;
    private Double baseWin;
    private Integer multiplier;
    private Double boostedWin;
    private Integer multiplierCount;
}
