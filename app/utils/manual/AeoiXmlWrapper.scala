/*
 * Copyright 2026 HM Revenue & Customs
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package utils.manual

import models.manual.xml.XmlRegime
import scala.xml.*

/** The root element of a CRS or FATCA submission message, carrying the namespaces the child sections rely on.
  *
  * CRS <crs:CRS_OECD xmlns:crs="urn:oecd:ties:crs:v3" … version="3.0"> FATCA <ftc:FATCA_OECD xmlns:ftc="urn:oecd:ties:fatca:v2" … version="2.0">
  */
class AeoiXmlWrapper(includeSchemaLocation: Boolean = false) {

  /** Wraps the given sections in the root element for the regime. */
  def wrap(regime: XmlRegime)(children: Node*): Elem =
    regime match {
      case XmlRegime.XML_CRS   => crs(children*)
      case XmlRegime.XML_FATCA => fatca(children*)
    }

  def crs(children: Node*): Elem =
    Elem(
      prefix = "crs",
      label = "CRS_OECD",
      attributes = rootAttributes(version = "3.0", schemaLocation = crsSchemaLocation),
      scope = crsNamespaces,
      minimizeEmpty = false,
      child = children*
    )

  def fatca(children: Node*): Elem =
    Elem(
      prefix = "ftc",
      label = "FATCA_OECD",
      attributes = rootAttributes(version = "2.0", schemaLocation = fatcaSchemaLocation),
      scope = fatcaNamespaces,
      minimizeEmpty = false,
      child = children*
    )

  private def rootAttributes(version: String, schemaLocation: String): MetaData =
    Attribute(None, "version", Text(version), schemaLocationAttribute(schemaLocation))

  private def schemaLocationAttribute(schemaLocation: String): MetaData =
    if (includeSchemaLocation) {
      Attribute("xsi", "schemaLocation", Text(schemaLocation), Null)
    } else {
      Null
    }

  private val xmlSchemaInstance = "http://www.w3.org/2001/XMLSchema-instance"

  private val crsNamespaces: NamespaceBinding =
    NamespaceBinding(
      "crs",
      "urn:oecd:ties:crs:v3",
      NamespaceBinding(
        "cfc",
        "urn:oecd:ties:commontypesfatcacrs:v2",
        NamespaceBinding(
          "stf",
          "urn:oecd:ties:crsstf:v5",
          NamespaceBinding(
            "sfa",
            "urn:oecd:ties:isocrstypes:v1",
            NamespaceBinding(
              "ftc",
              "urn:oecd:ties:fatca:v1",
              NamespaceBinding("xsi", xmlSchemaInstance, TopScope)
            )
          )
        )
      )
    )

  private val fatcaNamespaces: NamespaceBinding =
    NamespaceBinding(
      "ftc",
      "urn:oecd:ties:fatca:v2",
      NamespaceBinding(
        "sfa",
        "urn:oecd:ties:stffatcatypes:v2",
        NamespaceBinding("xsi", xmlSchemaInstance, TopScope)
      )
    )

  private val crsSchemaLocation =
    "urn:oecd:ties:crs:v3 CrsXML_v3.0.xsd " +
      "urn:oecd:ties:isocrstypes:v1 isocrstypes_v1.1.xsd " +
      "urn:oecd:ties:crsstf:v5 oecdcrstypes_v5.0.xsd " +
      "urn:oecd:ties:commontypesfatcacrs:v2 CommonTypesFatcaCrs_v2.0.xsd " +
      "urn:oecd:ties:fatca:v1 FatcaTypes_v1.2.xsd"

  private val fatcaSchemaLocation =
    "urn:oecd:ties:fatca:v2 FatcaXML_v2.0.1.xsd " +
      "urn:oecd:ties:stffatcatypes:v2 stffatcatypes_v2.0.xsd " +
      "urn:oecd:ties:isofatcatypes:v1 isofatcatypes_v1.2.xsd " +
      "urn:oecd:ties:stf:v4 oecdtypes_v4.2.xsd"
}
