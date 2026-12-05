package com.sportradar.gatez.controller;

import com.sportradar.gatez.dto.PredefinedSequenceResponse;
import com.sportradar.gatez.config.AppUiProperties;
import com.sportradar.gatez.service.ParameterParsingService;
import com.sportradar.gatez.service.SlotService;
import com.sportradar.gatez.service.gamelogic.dto.ParSheetDto;
import com.sportradar.gatez.service.gamelogic.dto.SettingsDto;
import com.sportradar.gatez.service.gamelogic.dto.SlotGameDto;
import com.sportradar.gatez.service.simulation.SimulationParamValidator;
import com.sportradar.gatez.service.simulation.SimulatorConfig;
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
    private final SimulatorConfig simulatorConfig;
    private final SimulationParamValidator simulationParamValidator;
    private final AppUiProperties appUiProperties;

    /** UI configuration served to the frontend: server-chosen default theme, default language, and
     *  the set of languages offered in the switcher. */
    public record UiConfigDto(String defaultTheme, String defaultLanguage, List<String> availableLanguages) {
    }

    @Operation(
            summary = "Get UI configuration",
            description = "Returns presentation settings for the frontend: the default color theme "
                    + "(light|dark) and default language (en|de|pl) for first-time visitors, plus the "
                    + "available languages. Configured server-side via app.ui.* in application.yaml."
    )
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "UI configuration retrieved successfully",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(implementation = UiConfigDto.class)))
    })
    @GetMapping("/ui-config")
    public ResponseEntity<UiConfigDto> uiConfig() {
        return ResponseEntity.ok(new UiConfigDto(
                appUiProperties.defaultTheme(),
                appUiProperties.defaultLanguage(),
                appUiProperties.availableLanguages()));
    }

    @Operation(
            summary = "Get simulation run configuration",
            description = "Returns the run-harness limits and defaults (spins cap/floor, default spins and stake) "
                    + "for the /par-sheet endpoint. Distinct from /settings, which describes the game math."
    )
    @ApiResponses(value = {
            @ApiResponse(
                    responseCode = "200",
                    description = "Simulator configuration retrieved successfully",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(implementation = SimulatorConfig.class))
            )
    })
    @GetMapping("/sim-config")
    public ResponseEntity<SimulatorConfig> simConfig() {
        return ResponseEntity.ok(simulatorConfig);
    }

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
            summary = "Generate a regulator par sheet",
            description = "Runs a large simulation and returns the full par-sheet dataset: RTP/stake-multiplier "
                    + "distributions, payout buckets, per-symbol and per-multiplier hit rates, and cascade-level distribution."
    )
    @ApiResponses(value = {
            @ApiResponse(
                    responseCode = "200",
                    description = "Par sheet generated successfully",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(implementation = ParSheetDto.class))
            ),
            @ApiResponse(responseCode = "400", description = "Invalid parameters")
    })
    @GetMapping("/par-sheet")
    public ResponseEntity<ParSheetDto> parSheet(
            @Parameter(description = "Number of spins to simulate. Minimum 1; the maximum is config-driven "
                    + "(see GET /slot/sim-config). The defaultValue here mirrors sim-config.defaultParSheetSpins.",
                    required = true, example = "1000000")
            @RequestParam(defaultValue = "1000000")
            @Min(value = 1, message = "Spins must be at least 1")
            @Max(value = SimulatorConfig.ABSOLUTE_SPINS_CEILING, message = "Spins exceed the absolute ceiling")
            Integer spins,

            @Parameter(description = "Bet amount per spin.", required = true, example = "1.00")
            @RequestParam(defaultValue = "1.00")
            @NotNull(message = "Stake is required")
            @AllowedBetSize
            Double stake) {

        simulationParamValidator.validateSpins(spins, "parSheet.spins");
        return ResponseEntity.of(slotService.runParSheet(spins, stake));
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

            @Parameter(description = "Sequence of predefined RNG values, separated by commas or underscores "
                    + "(underscores keep the URL free of percent-encoding).", required = true, example = "3_7_2_5_1_4")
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
