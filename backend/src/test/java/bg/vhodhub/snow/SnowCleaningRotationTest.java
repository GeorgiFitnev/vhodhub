package bg.vhodhub.snow;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class SnowCleaningRotationTest {
    private final UUID apartment1 = UUID.randomUUID();
    private final UUID apartment2 = UUID.randomUUID();
    private final UUID apartment3 = UUID.randomUUID();

    @Test
    void assignsEveryCalendarDayInApartmentNumberOrderAndRepeatsFairly() {
        List<SnowCleaningRotation.PlannedAssignment> plan = SnowCleaningRotation.plan(
                LocalDate.parse("2026-12-30"), LocalDate.parse("2027-01-03"),
                List.of(
                        new SnowCleaningRotation.Participant(apartment3, "3"),
                        new SnowCleaningRotation.Participant(apartment1, "1"),
                        new SnowCleaningRotation.Participant(apartment2, "2")));

        assertThat(plan).containsExactly(
                new SnowCleaningRotation.PlannedAssignment(LocalDate.parse("2026-12-30"), apartment1),
                new SnowCleaningRotation.PlannedAssignment(LocalDate.parse("2026-12-31"), apartment2),
                new SnowCleaningRotation.PlannedAssignment(LocalDate.parse("2027-01-01"), apartment3),
                new SnowCleaningRotation.PlannedAssignment(LocalDate.parse("2027-01-02"), apartment1),
                new SnowCleaningRotation.PlannedAssignment(LocalDate.parse("2027-01-03"), apartment2));
    }

    @Test
    void returnsNoAssignmentsWhenNoApartmentsParticipate() {
        assertThat(SnowCleaningRotation.plan(LocalDate.parse("2026-12-01"),
                LocalDate.parse("2026-12-01"), List.of())).isEmpty();
    }

    @Test
    void handlesTheLastRepresentableCalendarDate() {
        assertThat(SnowCleaningRotation.plan(LocalDate.MAX, LocalDate.MAX,
                List.of(new SnowCleaningRotation.Participant(apartment1, "1"))))
                .containsExactly(new SnowCleaningRotation.PlannedAssignment(LocalDate.MAX, apartment1));
    }
}
