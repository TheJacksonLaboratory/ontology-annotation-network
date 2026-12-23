package org.jax.oan.ontology;

import org.jax.oan.exception.OntologyAnnotationNetworkException;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.io.TempDir;
import org.monarchinitiative.phenol.annotations.formats.AnnotationReference;
import org.monarchinitiative.phenol.annotations.formats.EvidenceCode;
import org.monarchinitiative.phenol.annotations.io.hpo.DiseaseDatabase;
import org.monarchinitiative.phenol.io.OntologyLoader;
import org.monarchinitiative.phenol.ontology.data.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import org.monarchinitiative.phenol.ontology.data.TermId;

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class HpoOntologyAnnotationLoaderTest {

	HpoOntologyAnnotationLoader graphLoader;

	SqliteWriter sqliteWriter;

	@TempDir
	static Path tempDir;

	Ontology hpoOntology;

	@BeforeAll
	void setup() throws OntologyAnnotationNetworkException, IOException {
		this.sqliteWriter = new SqliteWriter(tempDir.resolve("test.db"));
		this.graphLoader = new HpoOntologyAnnotationLoader(sqliteWriter);
		graphLoader.load(Path.of("src/test/resources"), Set.of(DiseaseDatabase.OMIM, DiseaseDatabase.ORPHANET));
		this.hpoOntology = OntologyLoader.loadOntology(Path.of("src/test/resources/hp-simple-non-classified.json").toFile());
	}

	@Test
	void sqliteTablesExist() throws Exception {
		try (var statement = sqliteWriter.connection().createStatement()) {
			var rs = statement.executeQuery("SELECT name FROM sqlite_master WHERE type='table' AND name='phenotype'");
			assertTrue(rs.next());
		}
	}

	@Test
	void diseaseToPhenotypeStoresEvidence() throws Exception {
		try (var statement = sqliteWriter.connection().createStatement()) {
			var rs = statement.executeQuery(
				"SELECT evidence FROM disease_phenotype WHERE disease_id = 'OMIM:609153' AND phenotype_id = 'HP:0000002'");
			assertTrue(rs.next());
			assertEquals("IEA", rs.getString("evidence"));
			rs = statement.executeQuery(
				"SELECT evidence FROM disease_phenotype WHERE disease_id = 'OMIM:609153' AND phenotype_id = 'HP:0000003'");
			assertTrue(rs.next());
			assertEquals("PCS", rs.getString("evidence"));
		}
	}

	@Test
	void formatEvidenceIsDistinctAndOrdered() {
		var refs = List.of(
			AnnotationReference.of(TermId.of("PMID:1"), EvidenceCode.PCS),
			AnnotationReference.of(TermId.of("PMID:2"), EvidenceCode.PCS),
			AnnotationReference.of(TermId.of("OMIM:3"), EvidenceCode.IEA));
		assertEquals("PCS;IEA", HpoOntologyAnnotationLoader.formatEvidence(refs));
		assertEquals("", HpoOntologyAnnotationLoader.formatEvidence(List.of()));
	}

	@Test
	void phenotypes() throws Exception {
		try (var statement = sqliteWriter.connection().createStatement()) {
			var all = statement.executeQuery("SELECT COUNT(*) AS c FROM phenotype");
			all.next();
			assertEquals(7, all.getInt("c"));

			var one = statement.executeQuery("SELECT name FROM phenotype WHERE id = 'HP:0000005'");
			one.next();
			assertEquals("Fake term 5", one.getString("name"));
		}
	}

	@Test
	void phenotypeToPhenotype() throws Exception {
		try (var statement = sqliteWriter.connection().createStatement()) {
			var rs = statement.executeQuery(
					"SELECT child_id FROM phenotype_child WHERE parent_id = 'HP:0000001' ORDER BY child_id");
			List<String> children = new ArrayList<>();
			while (rs.next()) children.add(rs.getString("child_id"));
			assertEquals(List.of("HP:0000002", "HP:0000004"), children);
		}
	}

	@Test
	void diseases() throws Exception {
		try (var statement = sqliteWriter.connection().createStatement()) {
			var all = statement.executeQuery("SELECT COUNT(*) AS c FROM disease");
			all.next();
			assertEquals(3, all.getInt("c"));

			var one = statement.executeQuery("SELECT name, mondo_id FROM disease WHERE id = 'OMIM:619340'");
			one.next();
			assertEquals("Developmental and epileptic encephalopathy 96", one.getString("name"));
			assertEquals("MONDO:0000001", one.getString("mondo_id"));

			var orpha = statement.executeQuery("SELECT mondo_id FROM disease WHERE id = 'ORPHA:99999'");
			orpha.next();
			assertEquals("MONDO:0008854", orpha.getString("mondo_id"));
		}
	}

	@Test
	void genes() throws Exception {
		try (var statement = sqliteWriter.connection().createStatement()) {
			var all = statement.executeQuery("SELECT COUNT(*) AS c FROM gene");
			all.next();
			assertEquals(2, all.getInt("c"));

			var one = statement.executeQuery("SELECT id FROM gene WHERE name = 'NSF'");
			one.next();
			assertEquals("NCBIGene:4905", one.getString("id"));
		}
	}

	@Test
	void geneToPhenotype() throws Exception {
		try (var statement = sqliteWriter.connection().createStatement()) {
			var rs = statement.executeQuery(
					"SELECT COUNT(*) AS c FROM gene_phenotype WHERE gene_id = 'NCBIGene:4905'");
			rs.next();
			assertTrue(rs.getInt("c") > 0);
		}
	}

	@Test
	void assayToPhenotype() throws Exception {
		try (var statement = sqliteWriter.connection().createStatement()) {
			var all = statement.executeQuery("SELECT COUNT(*) AS c FROM assay");
			all.next();
			assertEquals(3, all.getInt("c"));

			var joined = statement.executeQuery(
					"SELECT COUNT(*) AS c FROM assay_phenotype WHERE phenotype_id = 'HP:0000004'");
			joined.next();
			assertEquals(2, joined.getInt("c"));

			var idFormat = statement.executeQuery("SELECT id FROM assay LIMIT 1");
			idFormat.next();
			assertTrue(idFormat.getString("id").startsWith("LOINC:"));
		}
	}

	@Test
	void diseaseToGene() throws Exception {
		try (var statement = sqliteWriter.connection().createStatement()) {
			var all = statement.executeQuery("SELECT COUNT(DISTINCT gene_id) AS c FROM disease_gene");
			all.next();
			assertEquals(2, all.getInt("c"));

			var filtered = statement.executeQuery(
					"SELECT gene_id FROM disease_gene WHERE disease_id = 'OMIM:619340'");
			List<String> geneIds = new ArrayList<>();
			while (filtered.next()) geneIds.add(filtered.getString("gene_id"));
			assertEquals(1, geneIds.size());
			assertTrue(geneIds.contains("NCBIGene:4905"));
		}
	}

	@Test
	void diseaseToPhenotype() throws Exception {
		try (var statement = sqliteWriter.connection().createStatement()) {
			var all = statement.executeQuery("SELECT COUNT(*) AS c FROM disease_phenotype");
			all.next();
			assertEquals(8, all.getInt("c"));

			var filtered = statement.executeQuery(
					"SELECT COUNT(*) AS c FROM disease_phenotype WHERE disease_id = 'OMIM:609153'");
			filtered.next();
			assertEquals(3, filtered.getInt("c"));

			var orpha = statement.executeQuery(
					"SELECT COUNT(*) AS c FROM disease_phenotype WHERE disease_id = 'ORPHA:99999'");
			orpha.next();
			assertEquals(3, orpha.getInt("c"));
		}
	}

	@Test
	void orphanetInheritanceAddsMissingModesOnly() throws Exception {
		try (var statement = sqliteWriter.connection().createStatement()) {
			var rs = statement.executeQuery(
					"SELECT phenotype_id, sex, onset, frequency, sources, evidence FROM disease_phenotype "
							+ "WHERE disease_id = 'ORPHA:99999' AND phenotype_id IN ('HP:0000006', 'HP:0000007') ORDER BY phenotype_id");
			assertTrue(rs.next());
			assertEquals("HP:0000006", rs.getString("phenotype_id"));
			assertEquals("PMID:00000000", rs.getString("sources"));
			assertEquals("PCS", rs.getString("evidence"));
			assertTrue(rs.next());
			assertEquals("HP:0000007", rs.getString("phenotype_id"));
			assertEquals("", rs.getString("sex"));
			assertEquals("", rs.getString("onset"));
			assertEquals("", rs.getString("frequency"));
			assertEquals("ORPHA:99999", rs.getString("sources"));
			assertEquals("TAS", rs.getString("evidence"));
			assertFalse(rs.next());
		}
	}

	@Test
	void orphanetInheritanceSkipsDiseasesNotInDiseaseData() throws Exception {
		try (var statement = sqliteWriter.connection().createStatement()) {
			var rs = statement.executeQuery("SELECT COUNT(*) AS c FROM disease_phenotype WHERE disease_id = 'ORPHA:88882'");
			rs.next();
			assertEquals(0, rs.getInt("c"));
		}
	}

	@Test
	void medicalActions() throws Exception {
		try (var statement = sqliteWriter.connection().createStatement()) {
			var actions = statement.executeQuery("SELECT COUNT(*) AS c FROM medical_action");
			actions.next();
			assertEquals(6, actions.getInt("c"));

			var positiveTargets = statement.executeQuery(
					"SELECT COUNT(*) AS c FROM medical_action_target WHERE disease_id = 'OMIM:609153'");
			positiveTargets.next();
			assertEquals(1, positiveTargets.getInt("c"));

			var positiveAnnotations = statement.executeQuery(
					"SELECT COUNT(*) AS c FROM medical_action_annotation WHERE disease_id = 'OMIM:609153'");
			positiveAnnotations.next();
			assertEquals(1, positiveAnnotations.getInt("c"));

			var bardetBiedlTargets = statement.executeQuery(
					"SELECT COUNT(*) AS c FROM medical_action_target WHERE medical_action_id IN ('MAXO:0000088','MAXO:0000011','MAXO:0000930')");
			bardetBiedlTargets.next();
			assertEquals(0, bardetBiedlTargets.getInt("c"));

			var noMatchTargets = statement.executeQuery(
					"SELECT COUNT(*) AS c FROM medical_action_target WHERE medical_action_id IN ('MAXO:0001110','MAXO:0000885')");
			noMatchTargets.next();
			assertEquals(0, noMatchTargets.getInt("c"));

			var totalAnnotations = statement.executeQuery("SELECT COUNT(*) AS c FROM medical_action_annotation");
			totalAnnotations.next();
			assertEquals(1, totalAnnotations.getInt("c"));
		}
	}


	@Test
	void formatSources() {
		List<AnnotationReference> singleReference = List.of(AnnotationReference.of(TermId.of("PMID:000913"), EvidenceCode.IEA));
		assertEquals("PMID:000913", HpoOntologyAnnotationLoader.formatSources(singleReference));
		List<AnnotationReference> multipleReferences = List.of(AnnotationReference.of(
				TermId.of("PMID:000913"), EvidenceCode.IEA), AnnotationReference.of(TermId.of("PMID:000924"), EvidenceCode.IEA));
		assertEquals("PMID:000913;PMID:000924", HpoOntologyAnnotationLoader.formatSources(multipleReferences));
	}

	@Test
	void formatFrequency() {
	}

	@Test
	void findMondoEquivalentFromSingleMatchingOne(){
		TermId targetId = TermId.of("ORPHA:619340");
		Term target = Term.builder(targetId).xrefs(
				List.of(
						new Dbxref("Orphanet:619340", "", null),
						new Dbxref("OMIM:619340", "", null)
				)
		).name("Bad Disease 1").build();
		Collection<Term> diseases = List.of(target);

		assertEquals(target, HpoOntologyAnnotationLoader.findMondoEquivalent(targetId, "Bad Disease 1", HpoOntologyAnnotationLoader.MondoXrefIndex.of(diseases)).orElse(null));
	}

	@Test
	void findMondoEquivalentFromMultipleMatchingTwo(){
		TermId targetId = TermId.of("ORPHA:619340");
		Term target = Term.builder(targetId).xrefs(
				List.of(
						new Dbxref("Orphanet:619340", "", null),
						new Dbxref("OMIM:619340", "", null)
				)
		).name("Bad Disease 2").build();
		Term target2 = Term.builder(targetId).xrefs(
				List.of(
						new Dbxref("Orphanet:619340", "", null),
						new Dbxref("OMIM:619340", "", null)
				)
		).name("Other Disease 3").build();
		Collection<Term> diseases = List.of(target, target2);

		assertEquals(target2, HpoOntologyAnnotationLoader.findMondoEquivalent(targetId, "Other Disease 3", HpoOntologyAnnotationLoader.MondoXrefIndex.of(diseases)).orElse(null));
	}

	@Test
	void findMondoEquivalentFromMultipleMatchingNoneByName(){
		TermId targetId = TermId.of("ORPHA:619340");
		Term target = Term.builder(targetId).xrefs(
				List.of(
						new Dbxref("Orphanet:619340", "", null),
						new Dbxref("OMIM:619340", "", null)
				)
		).name("Bad Disease 2").build();
		Term target2 = Term.builder(targetId).xrefs(
				List.of(
						new Dbxref("Orphanet:619340", "", null),
						new Dbxref("OMIM:619340", "", null)
				)
		).name("Other Disease 3").build();
		Collection<Term> diseases = List.of(target, target2);

		assertEquals(Optional.empty(), HpoOntologyAnnotationLoader.findMondoEquivalent(targetId, "Quadri Disease", HpoOntologyAnnotationLoader.MondoXrefIndex.of(diseases)));
	}

	@Test
	void mondoXrefIndexSkipsMalformedXrefs(){
		Term target = Term.builder(TermId.of("MONDO:0000001")).xrefs(
				List.of(
						new Dbxref("not a curie", "", null),
						new Dbxref("OMIM:619340", "", null)
				)
		).name("Bad Disease 1").build();

		HpoOntologyAnnotationLoader.MondoXrefIndex index = HpoOntologyAnnotationLoader.MondoXrefIndex.of(List.of(target));

		assertEquals(List.of(target), index.termsWithXref("OMIM:619340"));
	}


	@Test
	void phenotypeToCategory(){
		Map<TermId, String> pc = this.graphLoader.phenotypeToCategory(this.hpoOntology);
		assertTrue(pc.containsKey(TermId.of("HP:0100526")));
		assertEquals(pc.get(TermId.of("HP:0100526")), "Respiratory System");
		assertTrue((pc.containsKey(TermId.of("HP:0002086"))));
		assertEquals(pc.get(TermId.of("HP:0002086")), "Respiratory System");
		assertTrue((pc.containsKey(TermId.of("HP:0000001"))));
		assertEquals(pc.get(TermId.of("HP:0000001")), "Other");
	}

	@Test
	void deduplicateHgncEntrezIdsDropsLaterDuplicateEntrezId(@TempDir Path dir) throws Exception {
		Path hgnc = dir.resolve("hgnc_complete_set.txt");
		Files.write(hgnc, List.of(
				"hgnc_id\tsymbol\tname\tentrez_id",
				"HGNC:1\tGENE1\tGene One\t111",
				"HGNC:2\tGENE2\tGene Two\t222",
				"HGNC:3\tGENE2-DUP\tGene Two Duplicate\t222",
				"HGNC:4\tGENE3\tGene Three\t"
		));

		Path deduplicated = graphLoader.deduplicateHgncEntrezIds(hgnc);
		List<String> lines = Files.readAllLines(deduplicated);

		assertEquals(4, lines.size());
		assertTrue(lines.stream().anyMatch(l -> l.startsWith("HGNC:2\t")));
		assertTrue(lines.stream().noneMatch(l -> l.startsWith("HGNC:3\t")));
		assertTrue(lines.stream().anyMatch(l -> l.startsWith("HGNC:4\t")));
	}

	@Test
	void deduplicateHgncEntrezIdsReturnsOriginalPathWhenNoDuplicates(@TempDir Path dir) throws Exception {
		Path hgnc = dir.resolve("hgnc_complete_set.txt");
		Files.write(hgnc, List.of(
				"hgnc_id\tsymbol\tname\tentrez_id",
				"HGNC:1\tGENE1\tGene One\t111"
		));

		assertEquals(hgnc, graphLoader.deduplicateHgncEntrezIds(hgnc));
	}

	@Test
	void diseaseFtsRows() throws Exception {
		assertEquals(List.of("Fake Orphanet disease"), names("disease_fts", "disease_id", "ORPHA:99999", "primary"));
		assertEquals(Set.of("Bardet-Biedl Syndrome 1", "BBS1", "Bardet-Biedl syndrome type 1"),
			Set.copyOf(names("disease_fts", "disease_id", "ORPHA:99999", "synonym")));
		assertEquals(3, count("SELECT COUNT(*) FROM disease_fts WHERE kind = 'primary'"));
	}

	@Test
	void geneFtsRows() throws Exception {
		assertEquals(List.of("NSF"), names("gene_fts", "gene_id", "NCBIGene:4905", "primary"));
		assertTrue(names("gene_fts", "gene_id", "NCBIGene:4905", "synonym").containsAll(List.of("SKD2", "SEC18")));
		assertEquals(count("SELECT COUNT(*) FROM gene_fts"), count("SELECT COUNT(DISTINCT gene_id || LOWER(name)) FROM gene_fts"));
	}

	@Test
	void ftsMatchFindsSynonym() throws Exception {
		assertEquals(1, count("SELECT COUNT(*) FROM gene_fts WHERE gene_fts MATCH '\"sec18\"'"));
		assertEquals(1, count("SELECT COUNT(*) FROM disease_fts WHERE disease_fts MATCH '\"bbs1\"'"));
		assertTrue(count("SELECT COUNT(*) FROM gene_fts WHERE gene_fts MATCH '\"se\"*'") >= 1);
	}

	@Test
	void ftsTablesExist() throws Exception {
		assertEquals(2, count("SELECT COUNT(*) FROM sqlite_master WHERE name IN ('disease_fts', 'gene_fts')"));
		assertTrue(count("SELECT COUNT(*) FROM disease_fts") > 0);
		assertTrue(count("SELECT COUNT(*) FROM gene_fts") > 0);
	}

	private List<String> names(String table, String idColumn, String id, String kind) throws Exception {
		List<String> names = new ArrayList<>();
		try (var statement = sqliteWriter.connection().prepareStatement(
				"SELECT name FROM " + table + " WHERE " + idColumn + " = ? AND kind = ? ORDER BY rowid")) {
			statement.setString(1, id);
			statement.setString(2, kind);
			try (var rs = statement.executeQuery()) {
				while (rs.next()) names.add(rs.getString(1));
			}
		}
		return names;
	}

	private int count(String sql) throws Exception {
		try (var statement = sqliteWriter.connection().createStatement(); var rs = statement.executeQuery(sql)) {
			rs.next();
			return rs.getInt(1);
		}
	}

}
