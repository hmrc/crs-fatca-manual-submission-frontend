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

package models.viewModels

import models.{AccountBalance, Currency, NumberType}
import models.manual.account.{AccountPayment, WasAccountOpen, WhatAccountType}
import play.api.libs.json.{Json, OFormat}

import java.time.Instant

case class Account(
  haveNumber: Option[Boolean] = None,
  identifier: Option[String] = None,
  numberType: Option[NumberType] = None, // xml value
  whatIsAccountNumber: Option[String] = None,
  whatAccountType: Option[WhatAccountType] = None,
  accountId: AccountId,
  creationDateTime: Option[Instant] = None,
  isUndocumentedAccount: Option[Boolean] = None,
  isDormantAccount: Option[Boolean] = None,
  accountClosed: Option[Boolean] = None,
  isJointAccount: Option[Boolean] = None,
  havePayments: Option[Boolean] = None,
  wasAccountOpen: Option[WasAccountOpen] = None, // yws, no, not reported
  accountPayments: Option[Seq[AccountPayment]] = None,
  whatWasTheAccountBalance: Option[AccountBalance] = None, // for fatca
  howManyJointAccountHolders: Option[Int] = None,
  whatWasTheAccountCurrency: Option[Currency] = None // present when account is closed CRA

) {

  def accountNumber: Option[String] =
    (haveNumber, identifier, whatIsAccountNumber) match {
      case (Some(false), Some(value), None) => Some(value)
      case (Some(true), None, Some(value))  => Some(value)
      case (_, _, _)                        => None
    }
}

object Account {
  implicit val format: OFormat[Account] = Json.format[Account]
}
