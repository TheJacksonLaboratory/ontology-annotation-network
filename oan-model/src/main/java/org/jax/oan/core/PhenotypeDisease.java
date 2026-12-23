package org.jax.oan.core;

import org.monarchinitiative.phenol.ontology.data.TermId;

import java.util.List;

/**
 * A disease annotated to a queried phenotype, with its modes of inheritance and the evidence
 * codes supporting the annotation to that phenotype.
 */
public class PhenotypeDisease extends Disease {
	private final List<Phenotype> inheritance;
	private final List<String> evidence;

	/**
	 * Creates a disease row for a phenotype query.
	 *
	 * @param id          the disease identifier.
	 * @param name        the disease name.
	 * @param mondoId     the MONDO identifier of the disease.
	 * @param inheritance the modes of inheritance of the disease; {@code null} is treated as empty.
	 * @param evidence    the evidence codes of the annotation to the queried phenotype; {@code null}
	 *                    is treated as empty.
	 */
	public PhenotypeDisease(TermId id, String name, String mondoId, List<Phenotype> inheritance,
							List<String> evidence) {
		super(id, name, mondoId, null);
		this.inheritance = inheritance == null ? List.of() : inheritance;
		this.evidence = evidence == null ? List.of() : evidence;
	}

	/**
	 * Returns the modes of inheritance of the disease.
	 *
	 * @return the inheritance terms; empty if none.
	 */
	public List<Phenotype> getInheritance() {
		return inheritance;
	}

	/**
	 * Returns the evidence codes of the annotation to the queried phenotype.
	 *
	 * @return the evidence codes; empty if none.
	 */
	public List<String> getEvidence() {
		return evidence;
	}
}
