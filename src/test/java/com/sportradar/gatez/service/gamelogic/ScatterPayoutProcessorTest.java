package com.sportradar.gatez.service.gamelogic;

import com.sportradar.gatez.service.gamelogic.dto.SlotGameDto;
import com.sportradar.gatez.service.gamelogic.dto.payout.BaseDto;
import com.sportradar.gatez.service.gamelogic.dto.payout.SlotContactDto;
import com.sportradar.gatez.service.gamelogic.dto.payout.SlotContactsDto;
import com.sportradar.gatez.service.gamelogic.processors.P09_ScatterPayoutProcessor;
import org.junit.jupiter.api.Test;

import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Verifies the scatter (Zeus) payout is computed once on the settled final screen by exact count, folded
 * into that node's winAmount, and skipped below the scatter minimum.
 */
class ScatterPayoutProcessorTest {

    private static final int SCATTER_ID = 10;

    private P09_ScatterPayoutProcessor processor() {
        TreeMap<Integer, Double> payouts = new TreeMap<>();
        payouts.put(4, 2.5);
        payouts.put(5, 5.0);
        payouts.put(6, 50.0);
        return new P09_ScatterPayoutProcessor()
                .setScatterPayouts(payouts)
                .setScatterSymbolId(SCATTER_ID)
                .setScatterMinMatch(4);
    }

    private SlotContactsDto scatterContact(SlotGameDto node) {
        for (BaseDto dto : node.getPayoutData()) {
            if (dto instanceof SlotContactsDto c) {
                return c;
            }
        }
        return null;
    }

    @Test
    void paysExactCountFiveAtRoot() {
        SlotGameDto spin = FreeSpinsTestSupport.spinWithScatters(5);
        processor().processSpin(spin, null, 0, null, 2.0, null, 0);

        SlotContactsDto contacts = scatterContact(spin);
        assertNotNull(contacts, "scatter pay contact must be emitted");
        SlotContactDto c = contacts.getContacts().get(0);
        assertEquals(SCATTER_ID, c.getPayoutSymbolId());
        assertEquals(5, c.getContactSize());
        assertEquals(10.0, c.getSingularPayout(), 1e-9);   // 5.0x * stake 2.0
        assertEquals(10.0, spin.getWinAmount(), 1e-9);      // folded into node win
    }

    @Test
    void paysBigOnSixScatters() {
        SlotGameDto spin = FreeSpinsTestSupport.spinWithScatters(6);
        processor().processSpin(spin, null, 0, null, 1.0, null, 0);
        assertEquals(50.0, spin.getWinAmount(), 1e-9);
    }

    @Test
    void noPayBelowMinimum() {
        SlotGameDto spin = FreeSpinsTestSupport.spinWithScatters(3);
        processor().processSpin(spin, null, 0, null, 1.0, null, 0);
        assertNull(scatterContact(spin));
        assertEquals(0.0, spin.getWinAmount(), 1e-9);
    }

    @Test
    void skippedOffRoot() {
        SlotGameDto spin = FreeSpinsTestSupport.spinWithScatters(6);
        processor().processSpin(spin, null, 1, null, 1.0, null, 1);   // cascade level, not root
        assertNull(scatterContact(spin));
        assertEquals(0.0, spin.getWinAmount(), 1e-9);
    }
}
