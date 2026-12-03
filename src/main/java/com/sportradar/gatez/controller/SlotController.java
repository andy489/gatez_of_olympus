package com.sportradar.gatez.controller;

import com.sportradar.gatez.dto.PredefinedSequenceResponse;
import com.sportradar.gatez.service.ParameterParsingService;
import com.sportradar.gatez.service.SlotService;
import com.sportradar.gatez.service.gamelogic.dto.SettingsDto;
import com.sportradar.gatez.service.gamelogic.dto.SlotGameDto;
import com.sportradar.gatez.service.gamelogic.dto.SlotStatsDto;
import com.sportradar.gatez.validation.AllowedBetSize;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/slot")
@Validated
@RequiredArgsConstructor
@Tag(name = "Slot Game", description = "Gatez of Olympus slot machine endpoints")
public class SlotController {

    private final SlotService slotService;
    private final ParameterParsingService parameterParsingService;

    @Operation(
            summary = "Get game settings",
            description = "Retrieves the configuration and settings for the slot game including min/max bets, symbols, pay table, etc."
    )
    @ApiResponses(value = {
            @ApiResponse(
                    responseCode = "200",
                    description = "Game settings retrieved successfully",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(implementation = SettingsDto.class))
            )
    })
    @GetMapping("/settings")
    public ResponseEntity<SettingsDto> settings() {
        return ResponseEntity.of(slotService.settings());
    }

    @Operation(
            summary = "Spin the slot reels",
            description = "Performs a spin with the specified stake. Returns linearized cascade chain."
    )
    @ApiResponses(value = {
            @ApiResponse(
                    responseCode = "200",
                    description = "Spin completed successfully",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(implementation = SlotGameDto.class))
            ),
            @ApiResponse(
                    responseCode = "400",
                    description = "Invalid stake amount or validation failed"
            )
    })
    @GetMapping("/spin")
    public ResponseEntity<List<SlotGameDto>> spin(
            @Parameter(
                    description = "Bet amount per spin. Must be positive, in multiples of $0.20, and not exceed $100.00",
                    required = true,
                    example = "1.00"
            )
            @NotNull(message = "Stake is required")
            @AllowedBetSize
            @RequestParam Double stake
    ) {
        return ResponseEntity.of(slotService.spin(stake));
    }

    @Operation(
            summary = "Run statistical simulation",
            description = "Simulates a large number of spins to calculate RTP, volatility, and other statistics."
    )
    @ApiResponses(value = {
            @ApiResponse(
                    responseCode = "200",
                    description = "Simulation completed successfully",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(implementation = SlotStatsDto.class))
            ),
            @ApiResponse(
                    responseCode = "400",
                    description = "Invalid parameters"
            )
    })
    @GetMapping("/stats")
    public ResponseEntity<SlotStatsDto> stats(
            @Parameter(
                    description = "Number of spins to simulate (1 to 3,000,000)",
                    required = true,
                    example = "10000"
            )
            @RequestParam(defaultValue = "10000")
            @Min(value = 1, message = "Spins must be at least 1")
            @Max(value = 3000000, message = "Spins cannot exceed 3,000,000")
            Integer spins,

            @Parameter(
                    description = "Bet amount per spin. Must be positive, in multiples of $0.20, and not exceed $100.00",
                    required = true,
                    example = "1.00"
            )
            @RequestParam(defaultValue = "1.00")
            @NotNull(message = "Stake is required")
            @AllowedBetSize
            Double stake) {

        return ResponseEntity.of(slotService.runSimulation(spins, stake));
    }

    @Operation(
            summary = "Execute predefined RNG sequence",
            description = "Run a spin with a specific RNG sequence for deterministic QA replay."
    )
    @ApiResponses(value = {
            @ApiResponse(
                    responseCode = "200",
                    description = "Sequence executed successfully",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(implementation = PredefinedSequenceResponse.class))
            ),
            @ApiResponse(
                    responseCode = "400",
                    description = "Invalid sequence format or parameters"
            )
    })
    @GetMapping("/spin/sequence")
    public ResponseEntity<PredefinedSequenceResponse> spinWithSequence(
            @Parameter(description = "Bet amount per spin.", required = true, example = "1.00")
            @NotNull(message = "Stake is required")
            @AllowedBetSize
            @RequestParam Double stake,

            @Parameter(description = "Comma-separated sequence of predefined RNG values.", required = true, example = "3,7,2,5,1,4")
            @NotNull(message = "Sequence is required")
            @RequestParam String sequence) {

        try {
            List<Object> parsedSequence = parameterParsingService.parseSequence(sequence);
            PredefinedSequenceResponse response = slotService.spinWithPredefinedSequence(stake, parsedSequence);

            if (response.getError() != null) {
                return ResponseEntity.badRequest().body(response);
            }

            return ResponseEntity.ok(response);

        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(
                    PredefinedSequenceResponse.error("Invalid parameter: " + e.getMessage())
            );
        }
    }
}
