package org.jax.oan.repository;

import jakarta.inject.Singleton;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.jax.oan.core.*;
import org.monarchinitiative.phenol.ontology.data.TermId;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.*;

@Singleton
public class DiseaseRepository {
	private static final Logger log = LoggerFactory.getLogger(DiseaseRepository.class);
	private static final RankedSearch SEARCH = new RankedSearch("disease", "disease_fts", "disease_id", true);
	private final SqliteConnectionProvider connectionProvider;

	public DiseaseRepository(SqliteConnectionProvider connectionProvider) {
		this.connectionProvider = connectionProvider;
	}

	/**
	 * Find me a disease by query.
	 * @param termId - the termId of the disease
	 * @return List of diseases matching the query sorted by if the disease starts with.
	 */
	public Optional<Disease> findDiseaseById(TermId termId){
		try (Connection connection = connectionProvider.connection();
			 PreparedStatement statement = connection.prepareStatement(
				"SELECT id, name, mondo_id, description FROM disease WHERE id = ?")) {
			statement.setString(1, termId.getValue());
			try (ResultSet rs = statement.executeQuery()) {
				if (rs.next()) {
					return Optional.of(new Disease(TermId.of(rs.getString("id")), rs.getString("name"),
							rs.getString("mondo_id"), rs.getString("description")));
				}
				return Optional.empty();
			}
		} catch (Exception e) {
			log.warn("Repository query failed", e);
			return Optional.empty();
		}
	}

	/**
	 * Searches diseases by id, MONDO id, name and synonym, and returns one page of ranked results.
	 *
	 * @param query the text to search for.
	 * @param offset the number of ranked results to skip.
	 * @param limit the maximum number of results to return, or {@code -1} for no limit.
	 * @return the page and the number of matching diseases across all pages; an empty page with a total of zero if
	 * the query has no words or the search fails.
	 */
	public SearchPage<Disease> searchDiseases(String query, int offset, int limit) {
		try (Connection connection = connectionProvider.connection()) {
			return SEARCH.page(connection, "e.id, e.name, e.mondo_id, e.description", "disease", query, offset, limit,
					rs -> new Disease(TermId.of(rs.getString("id")), rs.getString("name"),
							rs.getString("mondo_id"), rs.getString("description")));
		} catch (Exception e) {
			log.error("Disease search failed", e);
			return new SearchPage<>(List.of(), 0);
		}
	}

	/**
	 * Give me all the genes that are expressed in this disease.
	 * @param termId the termId of the disease
	 * @return List of genes or empty list
	 */
	public Collection<Gene> findGenesByDisease(TermId termId) {
		List<Gene> genes = new ArrayList<>();
		try (Connection connection = connectionProvider.connection();
			 PreparedStatement statement = connection.prepareStatement(
				"SELECT g.id, g.name FROM disease_gene dg JOIN gene g ON g.id = dg.gene_id WHERE dg.disease_id = ?")) {
			statement.setString(1, termId.getValue());
			try (ResultSet rs = statement.executeQuery()) {
				while (rs.next()) {
					genes.add(new Gene(TermId.of(rs.getString("id")), rs.getString("name")));
				}
			}
		} catch (Exception e) {
			log.warn("Repository query failed", e);
			return Collections.emptyList();
		}
		return genes;
	}

	/**
	 * Splits a {@code ;}-joined column value into its parts.
	 *
	 * @param joined the joined value, such as {@code "PCS;IEA"}.
	 * @return the non-blank parts in order; empty if {@code joined} is empty.
	 */
	static List<String> splitJoined(String joined) {
		return Arrays.stream(joined.split(";")).filter(s -> !s.isBlank()).toList();
	}

	/**
	 * Give me all the phenotypes that manifest in this disease.
	 * @param termId the termId of the disease
	 * @return List of diseases or empty list
	 */
	public Collection<PhenotypeExtended> findPhenotypesByDisease(TermId termId){
		List<PhenotypeExtended> phenotypes = new ArrayList<>();
		try (Connection connection = connectionProvider.connection();
			 PreparedStatement statement = connection.prepareStatement(
				"SELECT p.id, p.name, p.category, dp.sex, dp.onset, dp.frequency, dp.sources, dp.evidence " +
						"FROM disease_phenotype dp JOIN phenotype p ON p.id = dp.phenotype_id WHERE dp.disease_id = ?")) {
			statement.setString(1, termId.getValue());
			try (ResultSet rs = statement.executeQuery()) {
				while (rs.next()) {
					PhenotypeMetadata metadata = new PhenotypeMetadata(rs.getString("sex"), rs.getString("onset"),
							rs.getString("frequency"), splitJoined(rs.getString("sources")),
							splitJoined(rs.getString("evidence")));
					phenotypes.add(new PhenotypeExtended(TermId.of(rs.getString("id")), rs.getString("name"),
							rs.getString("category"), metadata));
				}
			}
		} catch (Exception e) {
			log.warn("Repository query failed", e);
			return Collections.emptyList();
		}
		return phenotypes;
	}

	/**
	 * Give me all the medical actions for a disease with the phenotypes (or diseases) they clarify.
	 * @param termId the termId of the disease
	 * @return List of diseases or empty list
	 */
	public Collection<MedicalActionTargetExtended> findMedicalActionsByDisease(TermId termId){
		Map<String, String> actionNames = new LinkedHashMap<>();
		Map<String, List<OntologyEntity>> actionTargets = new LinkedHashMap<>();
		Map<String, Set<MedicalActionRelation>> actionRelations = new LinkedHashMap<>();
		try (Connection connection = connectionProvider.connection();
			 PreparedStatement statement = connection.prepareStatement(
				"SELECT mat.medical_action_id, ma.name AS action_name, mat.phenotype_id, p.name AS phenotype_name, mat.relation " +
						"FROM medical_action_target mat " +
						"JOIN medical_action ma ON ma.id = mat.medical_action_id " +
						"JOIN phenotype p ON p.id = mat.phenotype_id " +
						"WHERE mat.disease_id = ?")) {
			statement.setString(1, termId.getValue());
			try (ResultSet rs = statement.executeQuery()) {
				while (rs.next()) {
					String actionId = rs.getString("medical_action_id");
					String phenotypeId = rs.getString("phenotype_id");
					actionNames.putIfAbsent(actionId, rs.getString("action_name"));

					// The root node of hpo serves as a way to annotate to the disease being referenced
					// instead of a phenotype of the disease. We should map back before we return it.
					OntologyEntity target = phenotypeId.equals("HP:0000118")
							? new Phenotype(termId, rs.getString("phenotype_name"))
							: new Phenotype(TermId.of(phenotypeId), rs.getString("phenotype_name"));
					List<OntologyEntity> targets = actionTargets.computeIfAbsent(actionId, k -> new ArrayList<>());
					if (!targets.contains(target)) {
						targets.add(target);
					}
					actionRelations.computeIfAbsent(actionId, k -> new LinkedHashSet<>())
							.add(MedicalActionRelation.valueOf(rs.getString("relation")));
				}
			}
		} catch (Exception e) {
			log.warn("Repository query failed", e);
			return Collections.emptyList();
		}

		List<MedicalActionTargetExtended> actions = new ArrayList<>();
		for (String actionId : actionNames.keySet()) {
			actions.add(new MedicalActionTargetExtended(TermId.of(actionId), actionNames.get(actionId),
					new ArrayList<>(actionRelations.get(actionId)), actionTargets.get(actionId)));
		}
		return actions;
	}
}
