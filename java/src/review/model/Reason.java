package review.model;

/** One signal that moved a score: which signal, how many points, and the text shown in the output. */
public record Reason(String signal, int points, String text) {}
