package bg.vhodhub.snow;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

final class SnowCleaningRotation {
    record Participant(UUID apartmentId, String apartmentNumber) {}
    record PlannedAssignment(LocalDate date, UUID apartmentId) {}

    private SnowCleaningRotation() {}

    static List<PlannedAssignment> plan(LocalDate startDate, LocalDate endDate, List<Participant> participants) {
        List<Participant> ordered = participants.stream()
                .sorted(Comparator.comparing(Participant::apartmentNumber, String.CASE_INSENSITIVE_ORDER)
                        .thenComparing(Participant::apartmentNumber))
                .toList();
        if (ordered.isEmpty()) return List.of();

        List<PlannedAssignment> assignments = new ArrayList<>();
        int participantIndex = 0;
        for (LocalDate date = startDate; ; date = date.plusDays(1)) {
            assignments.add(new PlannedAssignment(date, ordered.get(participantIndex).apartmentId()));
            participantIndex = (participantIndex + 1) % ordered.size();
            if (date.equals(endDate)) break;
        }
        return List.copyOf(assignments);
    }
}
