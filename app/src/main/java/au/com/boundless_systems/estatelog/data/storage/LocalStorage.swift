// data/storage/LocalStorage.swift
protocol LocalStorage {
    func putString(key: String, value: String)
    func getString(key: String) -> String?
    func remove(key: String)
    func clear()
}