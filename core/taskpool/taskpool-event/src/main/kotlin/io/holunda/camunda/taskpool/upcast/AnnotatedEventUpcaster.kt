package io.holunda.camunda.taskpool.upcast

// TODO(axon5-upcasters): Temporarily disabled during the Axon Framework 5 migration.
// Restore historic-event compatibility before re-enabling this code and its tests.
// See specs/adr/012-temporarily-disable-legacy-upcasters.md.
//
// /**
//  * Marks a single event upcaster.
//  */
// @Target(AnnotationTarget.CLASS, AnnotationTarget.TYPE)
// @MustBeDocumented
// annotation class AnnotatedEventUpcaster(
//   /**
//    * Target class type name.
//    */
//   val targetClassTypeName: String,
//   /**
//    * Target revision, defaults to reserved value [NULL_VALUE] to indicate <code>null</code>.
//    */
//   val revision: String = NULL_VALUE,
//
//   /**
//    * Representation content type.
//    */
//   val representationContentType: RepresentationContentType = RepresentationContentType.XML
// ) {
//   /**
//    * Null value.
//    */
//   companion object {
//     const val NULL_VALUE = "SINGLE_EVENT_UPCASTER_NULL_VALUE"
//   }
// }
