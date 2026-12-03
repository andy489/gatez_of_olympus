package com.sportradar.gatez.service.gamelogic.dto.payout;

import com.fasterxml.jackson.annotation.JsonTypeName;
import com.sportradar.gatez.service.gamelogic.enumerated.MatchType;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;
import lombok.experimental.Accessors;

import java.util.List;

@Getter
@Setter
@Accessors(chain = true)
@ToString(callSuper = true)
@JsonTypeName("contacts")
public class SlotContactsDto extends BaseDto {

    private List<SlotContactDto> contacts;
    private MatchType matchType;
    private Double globalMultiplier;
}
