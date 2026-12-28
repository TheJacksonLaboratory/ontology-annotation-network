package org.jax.oan.core;

import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Describes one disease-to-phenotype annotation.
 *
 * @param sex the sex the annotation applies to, or an empty string.
 * @param onset the age of onset, or an empty string.
 * @param frequency the frequency of the phenotype in the disease, or an empty string.
 * @param sources the publications and databases the annotation is drawn from; empty if {@code null}.
 * @param evidence the evidence codes supporting the annotation, such as {@code PCS}; empty if {@code null}.
 */
public record PhenotypeMetadata(String sex, String onset, String frequency, List<String> sources, List<String> evidence) {

	public PhenotypeMetadata(String sex, String onset, String frequency, List<String> sources, List<String> evidence) {
		this.sex = sex;
		this.onset = onset;
		this.frequency = frequency;
		this.sources = sources == null ? Collections.emptyList() : sources;
		this.evidence = evidence == null ? Collections.emptyList() : evidence;
	}

	/**
	 * Creates metadata with no evidence codes.
	 *
	 * @param sex the sex the annotation applies to, or an empty string.
	 * @param onset the age of onset, or an empty string.
	 * @param frequency the frequency of the phenotype in the disease, or an empty string.
	 * @param sources the publications and databases the annotation is drawn from; empty if {@code null}.
	 */
	public PhenotypeMetadata(String sex, String onset, String frequency, List<String> sources) {
		this(sex, onset, frequency, sources, List.of());
	}

	@Override
	public boolean equals(Object o) {
		if (this == o) return true;
		if (o == null || getClass() != o.getClass()) return false;
		PhenotypeMetadata that = (PhenotypeMetadata) o;
		return Objects.equals(sex, that.sex) && Objects.equals(onset, that.onset) && Objects.equals(frequency, that.frequency)
				&& Objects.equals(sources, that.sources) && Objects.equals(evidence, that.evidence);
	}

	@Override
	public int hashCode() {
		return Objects.hash(sex, onset, frequency, sources, evidence);
	}
}
