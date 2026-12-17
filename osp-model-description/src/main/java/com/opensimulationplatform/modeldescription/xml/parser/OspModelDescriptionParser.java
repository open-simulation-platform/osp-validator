/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */

package com.opensimulationplatform.modeldescription.xml.parser;

import com.opensimulationplatform.modeldescription.xml.model.OspModelDescriptionType;

import javax.xml.XMLConstants;
import javax.xml.bind.JAXBContext;
import javax.xml.bind.JAXBIntrospector;
import javax.xml.bind.Unmarshaller;
import javax.xml.namespace.NamespaceContext;
import javax.xml.namespace.QName;
import javax.xml.stream.Location;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;
import javax.xml.stream.util.StreamReaderDelegate;
import javax.xml.transform.stream.StreamSource;
import javax.xml.validation.Schema;
import javax.xml.validation.SchemaFactory;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

public class OspModelDescriptionParser {

  public static final String NAMESPACE_1_0_0 = "https://open-simulation-platform.com/OspModelDescription/1.0.0";
  public static final String NAMESPACE_1_0_1 = "https://open-simulation-platform.com/OspModelDescription/1.0.1";

  /*
   * The JAXB model is generated from the latest schema. Every earlier released schema is a strict subset of it
   * (1.0.1 only adds the optional Variable 'axis' attribute), so older documents are validated against the schema
   * of their own version and then read as the latest version.
   */
  private static final String LATEST_NAMESPACE = NAMESPACE_1_0_1;
  private static final Map<String, String> SCHEMAS;

  static {
    Map<String, String> schemas = new LinkedHashMap<>();
    schemas.put(NAMESPACE_1_0_0, "/OspModelDescription-1.0.0.xsd");
    schemas.put(NAMESPACE_1_0_1, "/OspModelDescription-1.0.1.xsd");
    SCHEMAS = Collections.unmodifiableMap(schemas);
  }

  private LocationListener listener;

  public OspModelDescriptionType parse(File ospModelDescriptionFile) {
    XMLInputFactory inputFactory = XMLInputFactory.newFactory();
    SchemaFactory schemaFactory = SchemaFactory.newInstance(XMLConstants.W3C_XML_SCHEMA_NS_URI);
    try {
      String namespace = readRootNamespace(inputFactory, ospModelDescriptionFile);
      if (!SCHEMAS.containsKey(namespace)) {
        throw new IllegalArgumentException("Unsupported OspModelDescription namespace '" + namespace + "'. Supported namespaces: " + SCHEMAS.keySet());
      }
      if (!LATEST_NAMESPACE.equals(namespace)) {
        loadSchema(schemaFactory, namespace).newValidator().validate(new StreamSource(ospModelDescriptionFile));
      }
      return unmarshal(inputFactory, loadSchema(schemaFactory, LATEST_NAMESPACE), ospModelDescriptionFile, namespace);
    } catch (Exception e) {
      String message = "Unable to parse '" + ospModelDescriptionFile.getAbsolutePath() + "'";
      throw new RuntimeException(message, e);
    }
  }

  private static Schema loadSchema(SchemaFactory schemaFactory, String namespace) throws Exception {
    return schemaFactory.newSchema(OspModelDescriptionParser.class.getResource(SCHEMAS.get(namespace)));
  }

  private static String readRootNamespace(XMLInputFactory inputFactory, File file) throws IOException, XMLStreamException {
    try (FileInputStream fileInputStream = new FileInputStream(file)) {
      XMLStreamReader reader = inputFactory.createXMLStreamReader(fileInputStream);
      try {
        reader.nextTag();
        return reader.getNamespaceURI();
      } finally {
        reader.close();
      }
    }
  }

  private OspModelDescriptionType unmarshal(XMLInputFactory inputFactory, Schema schema, File file, String namespace) throws Exception {
    try (FileInputStream fileInputStream = new FileInputStream(file)) {
      XMLStreamReader reader = inputFactory.createXMLStreamReader(fileInputStream);
      if (!LATEST_NAMESPACE.equals(namespace)) {
        reader = new NamespaceMappingStreamReader(reader, namespace, LATEST_NAMESPACE);
      }
      listener = new LocationListener(reader);

      JAXBContext context = JAXBContext.newInstance(OspModelDescriptionType.class.getPackage().getName());

      Unmarshaller unmarshaller = context.createUnmarshaller();
      unmarshaller.setSchema(schema);
      unmarshaller.setListener(listener);

      return (OspModelDescriptionType) JAXBIntrospector.getValue(unmarshaller.unmarshal(reader));
    }
  }

  public Map<Object, Location> getLocations() {
    return this.listener.locations;
  }

  private static class NamespaceMappingStreamReader extends StreamReaderDelegate {
    private final String from;
    private final String to;

    NamespaceMappingStreamReader(XMLStreamReader reader, String from, String to) {
      super(reader);
      this.from = from;
      this.to = to;
    }

    private String map(String namespace) {
      return from.equals(namespace) ? to : namespace;
    }

    private QName map(QName name) {
      return from.equals(name.getNamespaceURI()) ? new QName(to, name.getLocalPart(), name.getPrefix()) : name;
    }

    @Override
    public String getNamespaceURI() {
      return map(super.getNamespaceURI());
    }

    @Override
    public String getNamespaceURI(String prefix) {
      return map(super.getNamespaceURI(prefix));
    }

    @Override
    public String getNamespaceURI(int index) {
      return map(super.getNamespaceURI(index));
    }

    @Override
    public String getAttributeNamespace(int index) {
      return map(super.getAttributeNamespace(index));
    }

    @Override
    public QName getName() {
      return map(super.getName());
    }

    @Override
    public QName getAttributeName(int index) {
      return map(super.getAttributeName(index));
    }

    @Override
    public NamespaceContext getNamespaceContext() {
      NamespaceContext context = super.getNamespaceContext();
      return new NamespaceContext() {
        @Override
        public String getNamespaceURI(String prefix) {
          return map(context.getNamespaceURI(prefix));
        }

        @Override
        public String getPrefix(String namespaceURI) {
          return context.getPrefix(to.equals(namespaceURI) ? from : namespaceURI);
        }

        @Override
        @SuppressWarnings({"rawtypes", "unchecked"})
        public Iterator getPrefixes(String namespaceURI) {
          return context.getPrefixes(to.equals(namespaceURI) ? from : namespaceURI);
        }
      };
    }
  }

  private static class LocationListener extends Unmarshaller.Listener {
    private final Map<Object, Location> locations;
    private final XMLStreamReader reader;

    public LocationListener(XMLStreamReader reader) {
      this.reader = reader;
      this.locations = new HashMap<>();
    }

    @Override
    public void beforeUnmarshal(Object target, Object parent) {
      locations.put(target, reader.getLocation());
    }
  }
}
