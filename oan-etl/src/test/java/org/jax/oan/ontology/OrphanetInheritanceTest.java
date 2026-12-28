package org.jax.oan.ontology;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class OrphanetInheritanceTest {

	private static final Path FIXTURE = Path.of("src/test/resources/en_product9_ages.xml");

	@Test
	void mapsModesInFileOrderWithoutDuplicates() throws IOException {
		Map<String, List<String>> modes = OrphanetInheritance.read(FIXTURE);
		assertEquals(List.of("HP:0000007", "HP:0000006"), modes.get("ORPHA:99999"));
	}

	@Test
	void dropsUnknownAndKeepsMappedModes() throws IOException {
		assertEquals(List.of("HP:0000006"), OrphanetInheritance.read(FIXTURE).get("ORPHA:88882"));
	}

	@Test
	void omitsDiseasesWithoutAMappedMode() throws IOException {
		Map<String, List<String>> modes = OrphanetInheritance.read(FIXTURE);
		assertEquals(Map.of(
				"ORPHA:99999", List.of("HP:0000007", "HP:0000006"),
				"ORPHA:88882", List.of("HP:0000006")), modes);
	}
}
