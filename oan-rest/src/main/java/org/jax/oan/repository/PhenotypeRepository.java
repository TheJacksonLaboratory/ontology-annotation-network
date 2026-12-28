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
public class PhenotypeRepository {
	private static final Logger log = LoggerFactory.getLogger(PhenotypeRepository.class);

	private final SqliteConnectionProvider connectionProvider;

	public PhenotypeRepository(SqliteConnectionProvider connectionProvider) {
		this.connectionProvider = connectionProvider;
	}

	private static final String DESCENDANTS_CTE =
			"WITH RECURSIVE descendants(id) AS (" +
					"SELECT ? UNION SELECT pc.child_id FROM phenotype_child pc JOIN descendants d ON pc.parent_id = d.id" +
					") ";

	/**
	 * Give me all the diseases that manifest this phenotype and its descendants.
	 * @param termId the termId of the phenotype
	 * @return List of diseases  or empty list
	 */
	public Collection<Disease> findDiseasesByTerm(TermId termId){
		List<Disease> diseases = new ArrayList<>();
		try (Connection connection = connectionProvider.connection();
			 PreparedStatement statement = connection.prepareStatement(DESCENDANTS_CTE +
				"SELECT DISTINCT d.id, d.name, d.mondo_id " +
				"FROM descendants desc " +
				"CROSS JOIN disease_phenotype dp ON dp.phenotype_id = desc.id " +
				"JOIN disease d ON d.id = dp.disease_id")) {
			statement.setString(1, termId.getValue());
			try (ResultSet rs = statement.executeQuery()) {
				while (rs.next()) {
					diseases.add(new Disease(TermId.of(rs.getString("id")), rs.getString("name"),
							rs.getString("mondo_id"), null));
				}
			}
		} catch (Exception e) {
			log.warn("Repository query failed", e);
			return Collections.emptyList();
		}
		return diseases;
	}

	private static final String INHERITANCE_ROOT = "HP:0000005";
	private static final String INHERITANCE_QUALIFIER = "HP:0034335";

	/**
	 * Finds the diseases that manifest a phenotype or its descendants, each with its modes of
	 * inheritance and the evidence codes of its annotations to that phenotype subtree.
	 * Modes of inheritance are the disease's own annotations to descendants of {@code HP:0000005},
	 * excluding {@code HP:0000005} itself and the inheritance qualifier {@code HP:0034335} subtree.
	 *
	 * @param termId the termId of the phenotype.
	 * @return the diseases with inheritance sorted by id and evidence codes sorted; an empty list if
	 *         the disease lookup fails. If the inheritance or evidence lookup fails, the diseases are
	 *         still returned with whatever was read before the failure and empty values otherwise.
	 */
	public Collection<PhenotypeDisease> findDiseaseAnnotationsByTerm(TermId termId) {
		Collection<Disease> diseases = findDiseasesByTerm(termId);
		if (diseases.isEmpty()) {
			return Collections.emptyList();
		}
		Map<String, List<Phenotype>> inheritance = new HashMap<>();
		Map<String, SortedSet<String>> evidence = new HashMap<>();
		try (Connection connection = connectionProvider.connection();
			 PreparedStatement modes = connection.prepareStatement(
					 "WITH RECURSIVE modes(id) AS (" +
							 "SELECT ? UNION SELECT pc.child_id FROM phenotype_child pc JOIN modes m ON pc.parent_id = m.id" +
							 "), qualifiers(id) AS (" +
							 "SELECT ? UNION SELECT pc.child_id FROM phenotype_child pc JOIN qualifiers q ON pc.parent_id = q.id" +
							 "), descendants(id) AS (" +
							 "SELECT ? UNION SELECT pc.child_id FROM phenotype_child pc JOIN descendants d ON pc.parent_id = d.id" +
							 ") " +
							 "SELECT DISTINCT dp.disease_id, p.id, p.name " +
							 "FROM disease_phenotype dp JOIN phenotype p ON p.id = dp.phenotype_id " +
							 "WHERE dp.phenotype_id IN (SELECT id FROM modes) " +
							 "AND dp.phenotype_id NOT IN (SELECT id FROM qualifiers) " +
							 "AND dp.phenotype_id <> ? " +
							 "AND dp.disease_id IN (SELECT dq.disease_id FROM disease_phenotype dq " +
							 "WHERE dq.phenotype_id IN (SELECT id FROM descendants)) " +
							 "ORDER BY p.id");
			 PreparedStatement codes = connection.prepareStatement(DESCENDANTS_CTE +
					 "SELECT dp.disease_id, dp.evidence FROM disease_phenotype dp " +
					 "WHERE dp.phenotype_id IN (SELECT id FROM descendants)")) {
			modes.setString(1, INHERITANCE_ROOT);
			modes.setString(2, INHERITANCE_QUALIFIER);
			modes.setString(3, termId.getValue());
			modes.setString(4, INHERITANCE_ROOT);
			try (ResultSet rs = modes.executeQuery()) {
				while (rs.next()) {
					inheritance.computeIfAbsent(rs.getString("disease_id"), k -> new ArrayList<>())
							.add(new Phenotype(TermId.of(rs.getString("id")), rs.getString("name")));
				}
			}
			codes.setString(1, termId.getValue());
			try (ResultSet rs = codes.executeQuery()) {
				while (rs.next()) {
					evidence.computeIfAbsent(rs.getString("disease_id"), k -> new TreeSet<>())
							.addAll(DiseaseRepository.splitJoined(rs.getString("evidence")));
				}
			}
		} catch (Exception e) {
			log.warn("Repository query failed", e);
		}
		List<PhenotypeDisease> annotated = new ArrayList<>();
		for (Disease disease : diseases) {
			annotated.add(new PhenotypeDisease(TermId.of(disease.getId()), disease.getName(), disease.getMondoId(),
					inheritance.get(disease.getId()),
					evidence.containsKey(disease.getId()) ? new ArrayList<>(evidence.get(disease.getId())) : null));
		}
		return annotated;
	}

	/**
	 * Give me all the genes that are expressed in diseases that manifest this phenotype and its descendants.
	 * @param termId the termId of the phenotype
	 * @return List of genes or empty list
	 */
	public Collection<Gene> findGenesByTerm(TermId termId) {
		List<Gene> genes = new ArrayList<>();
		try (Connection connection = connectionProvider.connection();
			 PreparedStatement statement = connection.prepareStatement(DESCENDANTS_CTE +
				"SELECT DISTINCT g.id, g.name " +
				"FROM descendants desc " +
				"CROSS JOIN disease_phenotype dp ON dp.phenotype_id = desc.id " +
				"JOIN disease_gene dg ON dg.disease_id = dp.disease_id " +
				"JOIN gene g ON g.id = dg.gene_id")) {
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
	 * Give me all the assays that measure this phenotype.
	 * @param termId the termId of the phenotype
	 * @return List of assays or empty list
	 */
	public Collection<Assay> findAssaysByTerm(TermId termId){
		List<Assay> assays = new ArrayList<>();
		try (Connection connection = connectionProvider.connection();
			 PreparedStatement statement = connection.prepareStatement(
				"SELECT a.id, a.name FROM assay_phenotype ap JOIN assay a ON a.id = ap.assay_id WHERE ap.phenotype_id = ?")) {
			statement.setString(1, termId.getValue());
			try (ResultSet rs = statement.executeQuery()) {
				while (rs.next()) {
					assays.add(new Assay(TermId.of(rs.getString("id")), rs.getString("name")));
				}
			}
		} catch (Exception e) {
			log.warn("Repository query failed", e);
			return Collections.emptyList();
		}
		return assays;
	}

	/**
	 * Give me all the assays that measure this phenotype.
	 * @param termId the termId of the phenotype
	 * @return List of assays or empty list
	 */
	public Collection<MedicalActionSourceExtended> findMedicalActionsByTerm(TermId termId){
		Map<String, String> actionNames = new LinkedHashMap<>();
		Map<String, Set<MedicalActionRelation>> actionRelations = new LinkedHashMap<>();
		Map<String, Set<String>> actionSources = new LinkedHashMap<>();
		try (Connection connection = connectionProvider.connection();
			 PreparedStatement statement = connection.prepareStatement(
				"SELECT mat.medical_action_id, ma.name AS action_name, mat.relation, maa.source " +
						"FROM medical_action_target mat " +
						"JOIN medical_action ma ON ma.id = mat.medical_action_id " +
						"JOIN medical_action_annotation maa ON maa.medical_action_id = mat.medical_action_id AND maa.phenotype_id = mat.phenotype_id " +
						"WHERE mat.phenotype_id = ?")) {
			statement.setString(1, termId.getValue());
			try (ResultSet rs = statement.executeQuery()) {
				while (rs.next()) {
					String actionId = rs.getString("medical_action_id");
					actionNames.putIfAbsent(actionId, rs.getString("action_name"));
					actionRelations.computeIfAbsent(actionId, k -> new LinkedHashSet<>())
							.add(MedicalActionRelation.valueOf(rs.getString("relation")));
					actionSources.computeIfAbsent(actionId, k -> new LinkedHashSet<>())
							.add(rs.getString("source"));
				}
			}
		} catch (Exception e) {
			log.warn("Repository query failed", e);
			return Collections.emptyList();
		}

		List<MedicalActionSourceExtended> medicalActions = new ArrayList<>();
		for (String actionId : actionNames.keySet()) {
			medicalActions.add(new MedicalActionSourceExtended(TermId.of(actionId), actionNames.get(actionId),
					new ArrayList<>(actionRelations.get(actionId)), new ArrayList<>(actionSources.get(actionId))));
		}
		return medicalActions;
	}
}
