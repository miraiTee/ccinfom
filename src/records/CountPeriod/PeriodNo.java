package records.CountPeriod;

public class PeriodNo {
    private static final String PREFIX = "CP";
    private static final int YEAR_WIDTH = 2;
    private static final int NUMBER_WIDTH = 7;
    private static final int MAX_NUMBER = 9_999_999;

    private int year;
    private int number;

    // Period No from db
    public PeriodNo(String periodNo) {
        validateFieldLength(periodNo, PREFIX.length() + YEAR_WIDTH + NUMBER_WIDTH);
        if (!periodNo.matches("CP\\d{9}")) {
            throw new IllegalArgumentException("Period number must look like CP + 2-digit year + 7 digits");
        }
        this.year = Integer.parseInt(periodNo.substring(2, 4));
        this.number = Integer.parseInt(periodNo.substring(4));
    }

    // New period no
    public PeriodNo(int year, int number) {
        if (year < 0 || year > 99) {
            throw new IllegalArgumentException("Year must be between 0 and 99");
        }
        if (number < 0 || number > MAX_NUMBER) {
            throw new IllegalArgumentException("Number must be between 0 and " + MAX_NUMBER);
        }
        this.year = year;
        this.number = number;
    }

    public void incrementYear() {
        year = (year + 1) % 100;
        number = 0;
    }

    public void incrementPeriodNo() {
        if (number == MAX_NUMBER) {
            throw new IllegalStateException("Period number limit reached");
        }
        number++;
    }

    private void validateFieldLength(String value, int length) {
        if (value == null || value.length() != length) {
            throw new IllegalArgumentException(
                    "Period number must be exactly " + length + " characters"
            );
        }
    }

    @Override
    public String toString() {
        return PREFIX
                + String.format("%0" + YEAR_WIDTH + "d", year)
                + String.format("%0" + NUMBER_WIDTH + "d", number);
    }
}

