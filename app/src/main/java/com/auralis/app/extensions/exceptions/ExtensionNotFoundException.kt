package com.auralis.app.extensions.exceptions

class ExtensionNotFoundException(val id: String?) : Exception("Extension not found: $id")