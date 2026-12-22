package org.jax.oan.ontology;

import org.jax.oan.exception.OntologyAnnotationNetworkRuntimeException;

import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Reads the modes of inheritance of Orphanet diseases from the Orphanet rare disease epidemiology file
 * ({@code en_product9_ages.xml}) and maps them to HPO terms.
 */
final class OrphanetInheritance {
	private static final Map<String, String> HPO_MODES = Map.of(
			"Autosomal recessive", "HP:0000007",
			"Autosomal dominant", "HP:0000006",
			"X-linked recessive", "HP:0001419",
			"X-linked dominant", "HP:0001423",
			"Mitochondrial inheritance", "HP:0001427",
			"Semi-dominant", "HP:0032113",
			"Oligogenic", "HP:0010983",
			"Y-linked", "HP:0001450",
			"Multigenic/multifactorial", "HP:0010982");

	private OrphanetInheritance() {
	}

	/**
	 * Reads the modes of inheritance of every disorder in the file.
	 *
	 * <p>Only {@code TypeOfInheritance} names are read; other names, such as the average age of onset, are ignored.
	 * Names without an HPO equivalent, such as {@code Not applicable} and {@code Unknown}, are skipped.
	 *
	 * @param product9 the Orphanet product 9 XML file.
	 * @return the HPO mode of inheritance ids, distinct and in file order, keyed by {@code ORPHA:<OrphaCode>}.
	 * Disorders left with no mode are absent.
	 * @throws IOException if the file cannot be read.
	 * @throws OntologyAnnotationNetworkRuntimeException if the file is not well-formed XML.
	 */
	static Map<String, List<String>> read(Path product9) throws IOException {
		XMLInputFactory factory = XMLInputFactory.newFactory();
		factory.setProperty(XMLInputFactory.SUPPORT_DTD, false);
		factory.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false);
		Map<String, List<String>> modesByDisease = new LinkedHashMap<>();
		try (InputStream in = Files.newInputStream(product9)) {
			XMLStreamReader xml = factory.createXMLStreamReader(in);
			Set<String> modes = new LinkedHashSet<>();
			String orphaCode = null;
			boolean inInheritance = false;
			while (xml.hasNext()) {
				int event = xml.next();
				if (event == XMLStreamConstants.START_ELEMENT) {
					switch (xml.getLocalName()) {
						case "Disorder" -> {
							modes.clear();
							orphaCode = null;
						}
						case "OrphaCode" -> orphaCode = xml.getElementText().strip();
						case "TypeOfInheritance" -> inInheritance = true;
						case "Name" -> {
							String mode = inInheritance ? HPO_MODES.get(xml.getElementText().strip()) : null;
							if (mode != null) {
								modes.add(mode);
							}
						}
						default -> { }
					}
				} else if (event == XMLStreamConstants.END_ELEMENT) {
					switch (xml.getLocalName()) {
						case "TypeOfInheritance" -> inInheritance = false;
						case "Disorder" -> {
							if (orphaCode != null && !modes.isEmpty()) {
								modesByDisease.put("ORPHA:" + orphaCode, List.copyOf(modes));
							}
						}
						default -> { }
					}
				}
			}
		} catch (XMLStreamException e) {
			throw new OntologyAnnotationNetworkRuntimeException("There was a problem with the Orphanet inheritance file format.", e);
		}
		return modesByDisease;
	}
}
