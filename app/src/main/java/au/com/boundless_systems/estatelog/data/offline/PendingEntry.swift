// data/offline/PendingEntry.swift
import Foundation

struct PendingEntry: Codable, Identifiable {
    let id: String
    let fieldId: String
    let value: String
    let timestamp: TimeInterval
    let contactId: String?

    init(
        id: String = UUID().uuidString,
        fieldId: String,
        value: String,
        timestamp: TimeInterval = Date().timeIntervalSince1970,
        contactId: String? = nil
    ) {
        self.id = id
        self.fieldId = fieldId
        self.value = value
        self.timestamp = timestamp
        self.contactId = contactId
    }
}