// app.js
// Router, screens, state, sync manager

// ─── App State ───────────────────────────────────────────
const AppState = {
    isOnline: true,
    currentScreen: 'dashboard',
    currentContact: null,
    currentProperty: null,

    setOnline: (online) => {
        AppState.isOnline = online
        const banner = document.getElementById('offline-banner')
        if (!online) {
            banner.classList.add('visible')
        } else {
            banner.classList.remove('visible')
        }
    }
}

// ─── Seed Data ───────────────────────────────────────────
const Data = {
    contacts: [
        {
            id: 'C-1234',
            name: 'John Smith',
            role: 'buyer',
            email: 'john@email.com',
            phone: '0412 345 678',
            propertyId: 'P-5678',
            history: [
                { note: 'Viewed 42 George St. Very interested.', date: 'Today 10:30am' },
                { note: 'Called to discuss price range. Budget $850k.', date: 'Yesterday 2:15pm' },
                { note: 'Initial enquiry via realestate.com.au', date: '3 days ago' }
            ]
        },
        {
            id: 'C-1235',
            name: 'Sarah Johnson',
            role: 'vendor',
            email: 'sarah@email.com',
            phone: '0423 456 789',
            propertyId: 'P-5679',
            history: [
                { note: 'Signed agency agreement.', date: 'Today 9:00am' },
                { note: 'Valuation completed. Listed at $920k.', date: '2 days ago' }
            ]
        },
        {
            id: 'C-1236',
            name: 'Michael Chen',
            role: 'tenant',
            email: 'mchen@email.com',
            phone: '0434 567 890',
            propertyId: 'P-5680',
            history: [
                { note: 'Lease renewal discussed. Happy to stay.', date: 'Yesterday 4:00pm' }
            ]
        },
        {
            id: 'C-1237',
            name: 'Emma Williams',
            role: 'buyer',
            email: 'emma@email.com',
            phone: '0445 678 901',
            propertyId: 'P-5678',
            history: [
                { note: 'Second inspection booked for Friday.', date: 'Today 11:00am' }
            ]
        }
    ],

    properties: [
        {
            id: 'P-5678',
            address: '42 George Street, Sydney NSW 2000',
            price: '$850,000',
            status: 'active',
            contactId: 'C-1235',
            bedrooms: 3,
            bathrooms: 2
        },
        {
            id: 'P-5679',
            address: '18 Park Avenue, Melbourne VIC 3000',
            price: '$920,000',
            status: 'active',
            contactId: 'C-1235',
            bedrooms: 4,
            bathrooms: 2
        },
        {
            id: 'P-5680',
            address: '7 River Road, Brisbane QLD 4000',
            price: '$450/week',
            status: 'active',
            contactId: 'C-1236',
            bedrooms: 2,
            bathrooms: 1
        },
        {
            id: 'P-5681',
            address: '55 Harbour View, Perth WA 6000',
            price: '$1,200,000',
            status: 'sold',
            contactId: 'C-1234',
            bedrooms: 5,
            bathrooms: 3
        }
    ]
}

// ─── Router ──────────────────────────────────────────────
const Router = {
    navigate: (screen, params = {}) => {
        // Hide all screens
        document.querySelectorAll('.screen')
            .forEach(s => s.classList.remove('active'))

        // Show target screen
        document.getElementById(screen)
            .classList.add('active')

        AppState.currentScreen = screen

        // Update nav
        const backBtn = document.getElementById('back-btn')
        const navTitle = document.getElementById('nav-title')

        if (screen === 'dashboard') {
            backBtn.style.display = 'none'
            navTitle.textContent = 'EstateLog'
        } else {
            backBtn.style.display = 'block'
        }

        // Render screen content
        Screens[screen]?.render(params)
    },

    back: () => {
        if (AppState.currentScreen === 'contact-detail') {
            Router.navigate('contacts')
        } else {
            Router.navigate('dashboard')
        }
    },

    // Called by native bridge on notification tap
    navigateFromPayload: (payload) => {
        if (payload.screen === 'contact_detail' && payload.contactId) {
            const contact = Data.contacts
                .find(c => c.id === payload.contactId)
            if (contact) {
                Router.navigate('contact-detail', { contact })
            }
        } else if (payload.screen === 'property_detail'
            && payload.propertyId) {
            const property = Data.properties
                .find(p => p.id === payload.propertyId)
            if (property) {
                Router.navigate('properties')
            }
        }
    }
}

// ─── Screens ─────────────────────────────────────────────
const Screens = {

    dashboard: {
        render: () => {
            document.getElementById('nav-title')
                .textContent = 'EstateLog'
            document.getElementById('dashboard-content')
                .innerHTML = `
                <div class="card">
                    <h3>Today's Activity</h3>
                    <p>3 viewings scheduled</p>
                    <p>2 follow-ups due</p>
                </div>

                <div class="card" onclick="Router.navigate('contacts')">
                    <h3>Recent Enquiry</h3>
                    <p>John Smith — 42 George St</p>
                    <p style="color:#1a73e8;font-size:13px;margin-top:4px">via realestate.com.au</p>
                </div>

                <div class="card" onclick="Router.navigate('contacts')">
                    <h3>👥 Contacts</h3>
                    <p>${Data.contacts.length} active contacts</p>
                </div>

                <div class="card" onclick="Router.navigate('properties')">
                    <h3>🏠 Properties</h3>
                    <p>${Data.properties.length} listings</p>
                </div>

                <div class="card">
                    <h3>📝 Quick Note</h3>
                    <div class="field-group" style="margin-top:12px">
                        <label>Note</label>
                        <textarea
                            id="dashboard-note-field"
                            placeholder="Type a note or use voice assistant...">
                        </textarea>
                        <div id="dashboard-note-field-status"
                            class="offline-saved"></div>
                    </div>
                    <button id="dashboard-note-btn" class="btn">
                        Save Note
                    </button>
                </div>
            `

            // Wire events after HTML is in the DOM
            // Avoids inline handler parsing issues entirely
            document.getElementById('dashboard-note-field')
                ?.addEventListener('input', (e) => {
                    FormHandler.onFieldInput(
                        'dashboard-note-field',
                        e.target.value
                    )
                })

            document.getElementById('dashboard-note-btn')
                ?.addEventListener('click', () => {
                    FormHandler.submit('dashboard-note-field', null)
                })
        }
    },

    contacts: {
        render: () => {
            document.getElementById('nav-title')
                .textContent = 'Contacts'
            document.getElementById('contacts-content')
                .innerHTML = Data.contacts.map(contact => `
                <div class="card"
                    onclick="Router.navigate('contact-detail',
                    { contact: Data.contacts.find(
                        c => c.id === '${contact.id}') })">
                    <span class="badge ${contact.role}">
                        ${contact.role}
                    </span>
                    <h3>${contact.name}</h3>
                    <p>${contact.email}</p>
                    <p>${contact.phone}</p>
                </div>
            `).join('')
        }
    },

    'contact-detail': {
        render: ({ contact }) => {
            if (!contact) return
            AppState.currentContact = contact
            document.getElementById('nav-title')
                .textContent = contact.name

            document.getElementById('contact-detail-content')
                .innerHTML = `
                <div class="card">
                    <span class="badge ${contact.role}">
                        ${contact.role}
                    </span>
                    <h3>${contact.name}</h3>
                    <p>${contact.email}</p>
                    <p>${contact.phone}</p>
                </div>

                <div class="card">
                    <h3>Log Interaction</h3>
                    <div class="field-group" style="margin-top:12px">
                        <label>Note</label>
                        <textarea
                            id="note-field"
                            placeholder="Type or use voice assistant..."
                            oninput="FormHandler.onFieldInput(
                                'note-field', this.value)">
                        </textarea>
                        <div id="note-field-status"
                            class="offline-saved"></div>
                    </div>
                    <button class="btn"
                        onclick="FormHandler.submit(
                            'note-field',
                            '${contact.id}')">
                        Save Note
                    </button>
                </div>

                <div class="card">
                    <h3>Interaction History</h3>
                    ${contact.history.map(h => `
                        <div class="history-item">
                            <p>${h.note}</p>
                            <p class="date">${h.date}</p>
                        </div>
                    `).join('')}
                </div>
            `
        }
    },

    properties: {
        render: () => {
            document.getElementById('nav-title')
                .textContent = 'Properties'
            document.getElementById('properties-content')
                .innerHTML = Data.properties.map(p => `
                <div class="card">
                    <span class="badge ${p.status}">
                        ${p.status}
                    </span>
                    <h3>${p.address}</h3>
                    <p>${p.price} · ${p.bedrooms}bd ${p.bathrooms}ba</p>
                </div>
            `).join('')
        }
    }
}

// ─── Form Handler ────────────────────────────────────────
// In app.js — update FormHandler

const FormHandler = {

    // Just track the value — don't save on every keystroke
    onFieldInput: (fieldId, value) => {
        // Only show offline indicator — no saving yet
        const status = document.getElementById(`${fieldId}-status`)
        if (!AppState.isOnline && value.trim()) {
            if (status) {
                status.textContent = '📝 Will save offline when you click Save'
                status.style.display = 'block'
            }
        } else {
            if (status) status.style.display = 'none'
        }
    },

    submit: (fieldId, contactId) => {
        const field = document.getElementById(fieldId)
        const value = field?.value?.trim()
        if (!value) return

        if (!AppState.isOnline) {
            // NOW save to native DataStore on button click
            NativeBridge.saveOfflineEntry(fieldId, value)
            const status = document.getElementById(`${fieldId}-status`)
            if (status) {
                status.textContent = '📦 Saved offline — will sync when connection restores'
                status.style.display = 'block'
            }
            field.value = ''
            return
        }

        // Online — save to localStorage (simulates BE)
        const notes = JSON.parse(
            localStorage.getItem('estatelog_notes') || '[]'
        )
        notes.push({
            id: Date.now().toString(),
            fieldId: fieldId,
            contactId: contactId,
            value: value,
            timestamp: new Date().toISOString()
        })
        localStorage.setItem('estatelog_notes', JSON.stringify(notes))

        console.log('[EstateLog] Note saved to localStorage:', value)

        field.value = ''
        const status = document.getElementById(`${fieldId}-status`)
        if (status) {
            status.textContent = '✓ Note saved'
            status.style.display = 'block'
            setTimeout(() => {
                status.style.display = 'none'
            }, 2000)
        }
    }
}

// ─── Sync Manager ────────────────────────────────────────
const SyncManager = {

    sync: async (pendingEntries) => {
        if (!pendingEntries || pendingEntries.length === 0) return

        console.log(`[Sync] Processing ${pendingEntries.length} entries`)

        const indicator = document.getElementById('sync-indicator')
        if (indicator) {
            indicator.textContent = `Syncing ${pendingEntries.length} offline entries...`
            indicator.classList.add('visible')
        }

        for (const entry of pendingEntries) {
            try {
                await new Promise(resolve => setTimeout(resolve, 300))

                // Save to localStorage
                const notes = JSON.parse(
                    localStorage.getItem('estatelog_notes') || '[]'
                )
                notes.push({
                    id: entry.id,
                    fieldId: entry.fieldId,
                    value: entry.value,
                    timestamp: new Date().toISOString(),
                    syncedFromOffline: true
                })
                localStorage.setItem('estatelog_notes', JSON.stringify(notes))

                console.log(`[Sync] Synced entry ${entry.id}:`, entry.value)
                NativeBridge.markAsSynced(entry.id)

                // Clear the field status indicator for this entry
                const fieldStatus = document.getElementById(
                    `${entry.fieldId}-status`
                )
                if (fieldStatus) {
                    fieldStatus.textContent = '✓ Synced successfully'
                    fieldStatus.style.color = '#2e7d32'  // green
                    fieldStatus.style.display = 'block'
                    // Hide after 3 seconds
                    setTimeout(() => {
                        fieldStatus.style.display = 'none'
                        fieldStatus.style.color = ''  // reset color
                    }, 3000)
                }

            } catch (e) {
                console.error(`[Sync] Failed for entry ${entry.id}`, e)

                // Update indicator to show failure
                const fieldStatus = document.getElementById(
                    `${entry.fieldId}-status`
                )
                if (fieldStatus) {
                    fieldStatus.textContent = '⚠️ Sync failed — will retry'
                    fieldStatus.style.color = '#e65100'  // orange
                }
            }
        }

        if (indicator) {
            indicator.textContent = '✓ All entries synced'
            setTimeout(() => {
                indicator.classList.remove('visible')
            }, 2000)
        }
    }
}

// ─── Init ────────────────────────────────────────────────
document.addEventListener('DOMContentLoaded', () => {

    // Wire back button
    document.getElementById('back-btn')
        .addEventListener('click', Router.back)

    // Render initial screen
    Router.navigate('dashboard')

    // Signal to native that JS is ready
    // Native will flush any queued events
    NativeBridge.notifyReady()

    console.log('[EstateLog] Web app initialised')
})