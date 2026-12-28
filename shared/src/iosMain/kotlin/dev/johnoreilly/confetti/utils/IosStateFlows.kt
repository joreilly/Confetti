package dev.johnoreilly.confetti.utils

import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

/**
 * Collects [flow] until the job is cancelled, for Swift that reads a state's value: a ViewModel's
 * state only loads while something collects it, as the screens do.
 */
fun startCollecting(flow: Flow<*>): Job = MainScope().launch { flow.collect {} }
