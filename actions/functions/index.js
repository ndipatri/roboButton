// // Create and Deploy Your First Cloud Functions
// // https://firebase.google.com/docs/functions/write-firebase-functions
//
// exports.helloWorld = functions.https.onRequest((request, response) => {
//  response.send("Hello from Firebase!");
// });

'use strict';

const functions = require('firebase-functions');

const {
  dialogflow,
  BasicCard,
  Permission,
  Suggestions,
} = require('actions-on-google');

const Particle = require('particle-api-js');
const https = require('https');
const querystring = require('querystring');

const app = dialogflow({debug: true});
exports.roboButton = functions.https.onRequest(app);

// The following are intents that help with basic conversational
// issues (welcome, user persistence, no-response, etc.)
app.intent('Default Welcome Intent', (conv) => {
  const name = conv.user.storage.userName;
  if (!name) {
    // Asks the user's permission to know their name, for personalization.
    conv.ask(new Permission({
      context: 'Hi there, to get to know you better',
      permissions: 'NAME',
    }));
  } else {
    conv.ask(`Hi again, ${name}. What would you like to do?`);
    conv.ask(new Suggestions('control button', 'list buttons'));
  }
 });

// Handle the Dialogflow follow-up intents
app.intent('Default Welcome Intent - custom', (conv, {command}) => {

  // regardless, we do need the list of available buttons

  if (command == 'command') {
    conv.ask('Got command ' + command);
  }
});

// Handle the Dialogflow intent named 'actions_intent_PERMISSION'. If user
// agreed to PERMISSION prompt, then boolean value 'permissionGranted' is true.
app.intent('actions_intent_PERMISSION', (conv, params, permissionGranted) => {
  if (!permissionGranted) {
    conv.ask(`OK, no worries. What would you like to do?`);
    conv.ask(new Suggestions('control button', 'list button'));
  } else {
    conv.user.storage.userName = conv.user.name.display;
    conv.ask(`Thanks, ${conv.user.storage.userName}. What would you like to do?`);
    conv.ask(new Suggestions('control button', 'list button'));
  }
});

// Handle the Dialogflow NO_INPUT intent.
// Triggered when the user doesn't provide input to the Action
app.intent('actions_intent_NO_INPUT', (conv) => {
  // Use the number of reprompts to vary response
  const repromptCount = parseInt(conv.arguments.get('REPROMPT_COUNT'));
  if (repromptCount === 0) {
    conv.ask('Hello? Remember? Buttons');
  } else if (repromptCount === 1) {
    conv.ask(`Please say what you want to do with buttons.`);
  } else if (conv.arguments.get('IS_FINAL_REPROMPT')) {
    conv.close(`Sorry we're having trouble. Let's ` +
      `try this again later. Goodbye.`);
  }
});

app.intent('control button', (conv, {button_name, state}) => {
    return handleControlButtonIntent(conv, button_name, state)
});

function handleControlButtonIntent(conv, button_name, state) {
  
  const particle = new Particle()

  if (!state) {
    // tell the user we don't know how to proceed if there's no ledState parameter
    return new Promise((resolve, reject) => {
       resolve(conv.close("I don't understand"));
    });
  }
  
  if (state !== 'on' && state !== 'off') {
    return new Promise((resolve, reject) => {
      resolve(conv.close(`I don't know how to turn the ${buttonName} ${state}`));
    });
  }
  
  const escapedButtonName = button_name.replace(' ', '_');
  
  return particle.login({
      username: 'ndipatri@gmail.com',
      password: '224AS1^C%$^B*8'
    })
    .then(authTokenData => changeButtonState(particle, authTokenData.body.access_token, state, escapedButtonName))
    .then(data => conv.close(button_name + ' has been turned ' + state))
    .catch(err => conv.close('Action failed!' + err));
}

app.catch((conv, e) => {
  console.error(e);
  conv.close("Oops. Something went wrong.");
});


// NJD TODO - the 'deviceName: name' filter in listDevices doesn't seem to work
// so it returns a list of all buttons.. the [1] is desk light,[0] is disco
// ball.. will need to fix this filter at some point.
//
// The filter only seems to work if you are logged in to a Product and
// not as i've done above as a user... just a guess

// NJD TODO - need to catch any errors from this promise and handle appropriate..
// see https://www.youtube.com/watch?time_continue=92&v=7IkUgCLr5oA @ 5:51
function changeButtonState(particle, token, state, buttonName) {
  return particle.listDevices({
      auth: token,
      deviceName: buttonName
    })
    .then(deviceData => particle.callFunction({
      deviceId: deviceData.body[0].id,
      name: 'updateState',
      argument: '::' + state + '::spst::',
      auth: token
    }));
}



