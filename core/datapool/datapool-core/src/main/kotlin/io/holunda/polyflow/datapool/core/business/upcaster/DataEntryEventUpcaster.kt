package io.holunda.polyflow.datapool.core.business.upcaster

// TODO(axon5-upcasters): Temporarily disabled during the Axon Framework 5 migration.
// Restore historic-event compatibility before re-enabling this code and its tests.
// See specs/adr/012-temporarily-disable-legacy-upcasters.md.
//
// import io.holunda.camunda.taskpool.api.business.DataEntryCreatedEvent
// import org.axonframework.conversion.SimpleSerializedType
// import org.axonframework.conversion.upcasting.event.IntermediateEventRepresentation
// import org.axonframework.conversion.upcasting.event.SingleEventUpcaster
// import org.dom4j.Document
// import org.dom4j.DocumentHelper
// import org.springframework.stereotype.Component
//
// /**
//  * Upcaster adding attributes applicationName, type and name to the event as specified in revision 2.
//  */
// @Component
// class DataEntryCreatedEventUpcaster : SingleEventUpcaster() {
//
//   public override fun canUpcast(ir: IntermediateEventRepresentation): Boolean =
//     ir.type.name == DataEntryCreatedEvent::class.qualifiedName &&
//       ir.type.revision == null
//
//
//   override fun doUpcast(ir: IntermediateEventRepresentation): IntermediateEventRepresentation =
//     ir.upcastPayload(
//       SimpleSerializedType(DataEntryCreatedEvent::class.qualifiedName, "2"),
//       Document::class.java
//     ) {
//       it.apply {
//         this.rootElement.add(DocumentHelper.createElement("applicationName").apply {
//           this.add(DocumentHelper.createText("unknown"))
//         })
//         this.rootElement.add(DocumentHelper.createElement("type").apply {
//           this.add(DocumentHelper.createText("unknown"))
//         })
//         this.rootElement.add(DocumentHelper.createElement("name").apply {
//           this.add(DocumentHelper.createText("unknown"))
//         })
//       }
//     }
// }
