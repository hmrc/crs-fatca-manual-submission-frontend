import play.sbt.routes.RoutesKeys
import sbt.Def
import uk.gov.hmrc.versioning.SbtGitVersioning.autoImport.majorVersion

import scala.collection.Seq

lazy val appName: String = "crs-fatca-manual-submission-frontend"

ThisBuild / majorVersion := 0
ThisBuild / scalaVersion := "3.3.5"
routesImport += "models.SubmissionsConstants.RegimeType"
routesImport += "queries.PathBinders.given"
routesImport += "java.time.LocalDateTime"
lazy val microservice = (project in file("."))
  .enablePlugins(PlayScala, SbtDistributablesPlugin)
  .disablePlugins(JUnitXmlReportPlugin) //Required to prevent https://github.com/scalatest/scalatest/issues/1427
  .settings(inConfig(Test)(testSettings): _*)
  .settings(ThisBuild / useSuperShell := false)
  .settings(CodeCoverageSettings.settings: _*)
  .settings(
    name := appName,
    RoutesKeys.routesImport ++= Seq(
      "models._",
      "uk.gov.hmrc.play.bootstrap.binders.RedirectUrl"
    ),
    TwirlKeys.templateImports ++= Seq(
      "play.twirl.api.HtmlFormat",
      "play.twirl.api.HtmlFormat._",
      "uk.gov.hmrc.govukfrontend.views.html.components._",
      "uk.gov.hmrc.hmrcfrontend.views.html.components._",
      "uk.gov.hmrc.hmrcfrontend.views.html.helpers._",
      "uk.gov.hmrc.hmrcfrontend.views.config._",
      "views.ViewUtils._",
      "models.Mode",
      "controllers.routes._",
      "viewmodels.govuk.all._"
    ),
    PlayKeys.playDefaultPort := 10039,
    scalacOptions ++= Seq(
      "-feature",
      "-Wconf:cat=deprecation:w",
      "-Wconf:cat=feature:w",
      "-Wconf:src=target/.*:s"
    ),
    scalacOptions ~= (_.distinct),
    libraryDependencies ++= AppDependencies(),
    retrieveManaged := true,
    // concatenate js
    Concat.groups := Seq(
      "javascripts/application.js" ->
        group(Seq(
          "javascripts/app.js",
          "javascripts/jquery-3.6.0.min.js",
          "javascripts/upload-spinner.js"
        ))
    ),
    pipelineStages          := Seq(digest),
    Assets / pipelineStages := Seq(concat, digest)
  )
addCommandAlias("testAll", "; scalafmtAll ; test ; it/test")
addCommandAlias(
  "precommit",
  "; clean ; scalafmtAll ; coverage ; test ; it/test ; coverageReport ; coverageOff"
)
addCommandAlias(
  "precommitCheck",
  "; clean ; scalafmtCheckAll ; coverage ; test ; it/test ; coverageReport ; coverageOff"
)
lazy val testSettings: Seq[Def.Setting[_]] = Seq(
  fork := true,
  unmanagedSourceDirectories += baseDirectory.value / "test-utils"
)

lazy val it =
  (project in file("it"))
    .enablePlugins(PlayScala)
    .dependsOn(microservice % "test->test")
