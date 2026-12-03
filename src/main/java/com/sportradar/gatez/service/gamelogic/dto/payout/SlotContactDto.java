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
@JsonTypeName("contact")
public class SlotContactDto extends BaseDto {

    private Integer contactSize;
    private Integer payoutSymbolId;

    private List<Integer> contact1DimPos;
    private List<Integer> contact1DimSym;

    private List<List<Integer>> contact2DimPos;
    private List<List<Integer>> contact2DimSym;

    private Double singularPayout;
    private Double multipliedPayout;

    private MatchType matchType;
    private Double globalMultiplier;
}
