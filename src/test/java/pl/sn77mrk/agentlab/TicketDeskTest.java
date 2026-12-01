package pl.sn77mrk.agentlab;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class TicketDeskTest {
    @Test
    void proposedTicketsArePendingUntilApproved() {
        var desk = new TicketDesk();
        var t = desk.propose("fix flaky test");
        assertEquals(TicketDesk.Status.PENDING, t.status());
        assertEquals(1, desk.count(TicketDesk.Status.PENDING));
        assertEquals(TicketDesk.Status.CREATED, desk.approve(t.id()).status());
        assertEquals(0, desk.count(TicketDesk.Status.PENDING));
        assertEquals(1, desk.count(TicketDesk.Status.CREATED));
    }

    @Test
    void unknownIdIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> new TicketDesk().approve("TCK-9"));
    }
}
