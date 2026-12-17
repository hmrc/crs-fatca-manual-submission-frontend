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

package utils

import models.manual.xml.XmlRegime
import org.scalatest.freespec.AnyFreeSpec
import org.scalatest.matchers.must.Matchers
import utils.manual.AeoiXmlWrapper

import scala.xml.{Elem, Null, Text, TopScope, XML}

class AeoiXmlWrapperSpec extends AnyFreeSpec with Matchers {

  private val wrapper = new AeoiXmlWrapper

  private val crsMessageSpec: Elem =
    <crs:MessageSpec>
      <crs:MessageType>CRS</crs:MessageType>
    </crs:MessageSpec>

  private val fatcaMessageSpec: Elem =
    <sfa:MessageSpec>
      <sfa:MessageType>FATCA</sfa:MessageType>
    </sfa:MessageSpec>

  "AeoiXmlWrapper.crs" - {

    "must build a crs:CRS_OECD root with the version and namespaces the sections need" in {
      val result = wrapper.crs(crsMessageSpec)

      result.prefix mustBe "crs"
      result.label mustBe "CRS_OECD"
      result.attributes.asAttrMap("version") mustBe "3.0"

      val serialised = result.toString
      serialised must include("xmlns:crs=\"urn:oecd:ties:crs:v3\"")
      serialised must include("xmlns:cfc=\"urn:oecd:ties:commontypesfatcacrs:v2\"")
      serialised must include("xmlns:stf=\"urn:oecd:ties:crsstf:v5\"")
      serialised must include("xmlns:sfa=\"urn:oecd:ties:isocrstypes:v1\"")
      serialised must include("xmlns:ftc=\"urn:oecd:ties:fatca:v1\"")
      serialised must include("xmlns:xsi=\"http://www.w3.org/2001/XMLSchema-instance\"")
      serialised must not include "xsi:schemaLocation"
    }

    "must keep the wrapped sections, in the order given" in {
      val result = wrapper.crs(crsMessageSpec, crsMessageSpec)

      (result \ "MessageSpec").size mustBe 2
      (result \ "MessageSpec" \ "MessageType").map(_.text) mustBe Seq("CRS", "CRS")
    }

    "must serialize to a document whose root is namespace qualified" in {
      val document = wrapper.crs(crsMessageSpec).toString
      val parsed   = XML.loadString(document)

      parsed.label mustBe "CRS_OECD"
      parsed.namespace mustBe "urn:oecd:ties:crs:v3"
      (parsed \ "MessageSpec" \ "MessageType").text mustBe "CRS"
    }
  }

  "AeoiXmlWrapper.fatca" - {

    "must build an ftc:FATCA_OECD root with the version and namespaces the sections need" in {
      val result = wrapper.fatca(fatcaMessageSpec)

      result.prefix mustBe "ftc"
      result.label mustBe "FATCA_OECD"
      result.attributes.asAttrMap("version") mustBe "2.0"

      val serialised = result.toString
      serialised must include("xmlns:ftc=\"urn:oecd:ties:fatca:v2\"")
      serialised must include("xmlns:sfa=\"urn:oecd:ties:stffatcatypes:v2\"")
      serialised must include("xmlns:xsi=\"http://www.w3.org/2001/XMLSchema-instance\"")
      serialised must not include "xsi:schemaLocation"
    }

    "must serialize to a document whose root is namespace qualified" in {
      val document = wrapper.fatca(fatcaMessageSpec).toString
      val parsed   = XML.loadString(document)

      parsed.label mustBe "FATCA_OECD"
      parsed.namespace mustBe "urn:oecd:ties:fatca:v2"
      (parsed \ "MessageSpec" \ "MessageType").text mustBe "FATCA"
    }

    "must accept an empty body" in {
      val result = wrapper.fatca()

      result.child.filter(_.isInstanceOf[Elem]) mustBe empty
    }
  }

  "AeoiXmlWrapper with schemaLocation enabled" - {

    "must emit xsi:schemaLocation for a CRS root" in {
      val result = new AeoiXmlWrapper(includeSchemaLocation = true).crs(crsMessageSpec).toString

      result must include("xsi:schemaLocation=\"urn:oecd:ties:crs:v3 CrsXML_v3.0.xsd")
    }

    "must emit xsi:schemaLocation for a FATCA root" in {
      val result = new AeoiXmlWrapper(includeSchemaLocation = true).fatca(fatcaMessageSpec).toString

      result must include("xsi:schemaLocation=\"urn:oecd:ties:fatca:v2 FatcaXML_v2.0.1.xsd")
    }
  }

  "AeoiXmlWrapper.wrap" - {

    "must build the CRS root for a CRS report" in {
      wrapper.wrap(XmlRegime.XML_CRS)(crsMessageSpec).label mustBe "CRS_OECD"
    }

    "must build the FATCA root for a FATCA report" in {
      wrapper.wrap(XmlRegime.XML_FATCA)(fatcaMessageSpec).label mustBe "FATCA_OECD"
    }

    "must leave the wrapped sections untouched" in {
      val section = Elem("crs", "MessageSpec", Null, TopScope, minimizeEmpty = false, Elem("crs", "MessageType", Null, TopScope, false, Text("CRS")))

      val result = wrapper.wrap(XmlRegime.XML_CRS)(section)

      (result \ "MessageSpec" \ "MessageType").text mustBe "CRS"
    }
  }
}
