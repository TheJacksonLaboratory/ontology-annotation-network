package org.jax.oan.repository;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Turns free-text search queries into the patterns, keys and full-text expressions the search SQL binds.
 */
final class SearchQuery {
	private static final String SEPARATORS = "[-\\s]+";
	private static final String NON_WORD = "[^\\p{L}\\p{N}]+";

	private SearchQuery() {
	}

	/**
	 * Builds a case-insensitive SQL LIKE pattern in which each run of spaces or hyphens matches any text.
	 *
	 * @param query the text the user searched for.
	 * @return the pattern, such as {@code %loeys%dietz%}, or an empty optional if the query has nothing but separators.
	 */
	static Optional<String> likePattern(String query) {
		String terms = query.strip().toLowerCase().replaceAll(SEPARATORS, "%").replaceAll("^%+|%+$", "");
		return terms.isEmpty() ? Optional.empty() : Optional.of("%" + terms + "%");
	}

	/**
	 * Takes the local part of an id-like query, the text after its last colon, so the prefix the user typed is ignored.
	 *
	 * @param query the text the user searched for.
	 * @return the lowercase local part, such as {@code 2200} for {@code Gene:2200} or {@code 2200}; the whole stripped,
	 * lowercased query if it has no colon.
	 */
	static String localId(String query) {
		String q = query.strip().toLowerCase();
		return q.substring(q.lastIndexOf(':') + 1);
	}

	/**
	 * Normalizes text for exact and starts-with comparisons by lowercasing it and removing spaces and hyphens.
	 *
	 * @param text the text to normalize.
	 * @return the normalized key, such as {@code loeysdietz} for {@code Loeys- Dietz}.
	 */
	static String key(String text) {
		return text.toLowerCase().replaceAll(SEPARATORS, "");
	}

	/**
	 * Splits a query into lowercase words the way the full-text index tokenizes names.
	 *
	 * @param query the text the user searched for.
	 * @return the words in order, split on every character that is not a letter or digit; empty if there are none.
	 */
	static List<String> tokens(String query) {
		return Arrays.stream(query.toLowerCase().split(NON_WORD))
				.filter(token -> !token.isEmpty())
				.toList();
	}

	/**
	 * Builds an FTS5 match expression that requires every word, treating the last word as a prefix.
	 *
	 * <p>Each word is double-quoted, so words such as {@code or}, {@code not} and {@code near} match as text rather than
	 * as FTS5 operators.
	 *
	 * @param tokens the words from {@link #tokens(String)}; must not be empty.
	 * @return the match expression, such as {@code "marfan" "synd"*}.
	 */
	static String ftsMatch(List<String> tokens) {
		return tokens.stream().map(token -> "\"" + token + "\"").collect(Collectors.joining(" ")) + "*";
	}
}
