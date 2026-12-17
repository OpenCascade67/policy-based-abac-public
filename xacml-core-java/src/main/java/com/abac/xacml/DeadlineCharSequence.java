package com.abac.xacml;

/** A CharSequence that fails once a deadline passes, so a runaway regular expression stops. */
final class DeadlineCharSequence implements CharSequence {

    static final class TimeoutException extends RuntimeException {
        TimeoutException() {
            super("The regular expression took too long to evaluate.", null, false, false);
        }
    }

    private final CharSequence inner;
    private final long deadline;

    DeadlineCharSequence(CharSequence inner, long deadlineNanos) {
        this.inner = inner;
        this.deadline = deadlineNanos;
    }

    @Override
    public int length() {
        return inner.length();
    }

    @Override
    public char charAt(int index) {
        if (System.nanoTime() > deadline) throw new TimeoutException();
        return inner.charAt(index);
    }

    @Override
    public CharSequence subSequence(int start, int end) {
        return new DeadlineCharSequence(inner.subSequence(start, end), deadline);
    }

    @Override
    public String toString() {
        return inner.toString();
    }
}
