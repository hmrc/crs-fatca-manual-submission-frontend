package models.manual.xml

sealed trait  SubmissionError extends Exception {
  def message: String

  def getMessage: String 
}

case class XmlProcessingError(message: String) extends SubmissionError {
  override def getMessage: String = message
}

case class FiDetailsNotFound(message: String) extends SubmissionError {
  override def getMessage: String = message
}

