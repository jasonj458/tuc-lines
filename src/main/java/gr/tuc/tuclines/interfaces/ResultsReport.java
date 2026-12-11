package gr.tuc.tuclines.interfaces;

import java.util.List;

/**
 * Η απάντηση του {@code POST /agency-service/results}: {@code {stored, unknownRequestIds, errors}}.
 *
 * <p>Ο οδηγός ζητά να ελέγχεται: ένα άγνωστο requestId ή ένα σφάλμα εγγραφής δεν διορθώνεται
 * με επανάληψη, οπότε καταγράφεται και δεν ξαναστέλνεται.</p>
 *
 * @param stored            πόσα αποτελέσματα αποθηκεύτηκαν
 * @param unknownRequestIds τα requestId που δεν αναγνωρίστηκαν
 * @param errors            περιγραφές για τα αποτελέσματα με λάθη
 */
public record ResultsReport(int stored, List<String> unknownRequestIds, List<String> errors) {

    public ResultsReport {
        if (stored < 0) {
            throw new IllegalArgumentException("stored must not be negative: " + stored);
        }
        unknownRequestIds = unknownRequestIds == null ? List.of() : List.copyOf(unknownRequestIds);
        errors = errors == null ? List.of() : List.copyOf(errors);
    }

    /** {@code true} όταν αποθηκεύτηκαν όλα τα αποτελέσματα της παρτίδας χωρίς σφάλματα. */
    public boolean isComplete(int submittedCount) {
        return stored == submittedCount && unknownRequestIds.isEmpty() && errors.isEmpty();
    }
}
