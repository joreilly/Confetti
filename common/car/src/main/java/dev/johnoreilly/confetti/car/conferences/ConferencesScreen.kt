package dev.johnoreilly.confetti.car.conferences

import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.model.Action
import androidx.car.app.model.ItemList
import androidx.car.app.model.ListTemplate
import androidx.car.app.model.Row
import androidx.car.app.model.Template
import dev.johnoreilly.confetti.car.CarGraph
import dev.johnoreilly.confetti.presentation.ConferencesComponent
import dev.johnoreilly.confetti.GetConferencesQuery
import dev.johnoreilly.confetti.car.R
import dev.johnoreilly.confetti.car.ui.ErrorScreen
import dev.johnoreilly.confetti.car.ui.MoreScreen
import dev.johnoreilly.confetti.car.utils.invalidateOn
import dev.johnoreilly.confetti.car.utils.screenViewModel
import dev.johnoreilly.confetti.di.graph

class ConferencesScreen(
    carContext: CarContext,
) : Screen(carContext) {

    private val component: ConferencesComponent =
        screenViewModel {
            carContext.graph<CarGraph>().viewModels.conferences.create(
                onConferenceSelected = { conference -> screenManager.push(MoreScreen(carContext, conference)) },
            )
        }

    init {
        invalidateOn(component.uiState)
    }

    override fun onGetTemplate(): Template {

        val result = component.uiState.value

        var listBuilder = ItemList.Builder()
        val loading = when (result) {
            ConferencesComponent.Loading -> {
                true
            }

            ConferencesComponent.Error -> {
                return ErrorScreen(carContext, R.string.auto_conferences_failed).onGetTemplate()
            }

            is ConferencesComponent.Success -> {
                listBuilder = createConferencesList(result.conferenceListByYear)
                false
            }
        }

        val items = listBuilder.build()
        return ListTemplate.Builder().apply {
            setTitle(carContext.getString(R.string.app_name))
            setHeaderAction(Action.BACK)
            setLoading(loading)
            if (!loading) {
                setSingleList(items)
            }
        }.build()
    }

    private fun createConferencesList(conferenceListByYear: Map<Int, List<GetConferencesQuery.Conference>>): ItemList.Builder {
        val listBuilder = ItemList.Builder()
        conferenceListByYear.forEach { (year, conferenceList) ->
            for (conference in conferenceList) {
                listBuilder.addItem(
                    Row.Builder()
                        .setTitle(conference.name)
                        .setOnClickListener {
                            component.onConferenceClicked(conference = conference)
                        }
                        .build()
                )
            }
        }

        return listBuilder
    }
}