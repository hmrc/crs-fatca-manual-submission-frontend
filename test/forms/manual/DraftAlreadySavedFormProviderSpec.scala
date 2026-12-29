package forms.manual

import forms.behaviours.BooleanFieldBehaviours
import play.api.data.FormError

class DraftAlreadySavedFormProviderSpec extends BooleanFieldBehaviours {

  val requiredKey = "draftAlreadySaved.error.required"
  val invalidKey  = "error.boolean"

  val form = new DraftAlreadySavedFormProvider()()

  ".value" - {

    val fieldName = "value"

    behave like booleanField(
      form,
      fieldName,
      invalidError = FormError(fieldName, invalidKey)
    )

    behave like mandatoryField(
      form,
      fieldName,
      requiredError = FormError(fieldName, requiredKey)
    )
  }
}
