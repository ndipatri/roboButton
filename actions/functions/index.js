// // Create and Deploy Your First Cloud Functions
// // https://firebase.google.com/docs/functions/write-firebase-functions
//
// exports.helloWorld = functions.https.onRequest((request, response) => {
//  response.send("Hello from Firebase!");
// });

'use strict';

const functions = require('firebase-functions');

const { dialogflow } = require('actions-on-google');

const Particle = require('particle-api-js');
const https = require('https');
const querystring = require('querystring');

const app = dialogflow({debug: true});

exports.roboButton = functions.https.onRequest(app);
app.intent('make_name', (conv, {button_name, state}) => {
    return handleMakeNameIntent(conv, button_name, state)
});

function handleMakeNameIntent(conv, button_name, state) {
  
  const particle = new Particle()

  if (!state) {
    // tell the user we don't know how to proceed if there's no ledState parameter
    return new Promise((resolve, reject) => {
       resolve(conv.close("I don't understand"));
    });
  }
  
  if (state !== 'on' && state !== 'off') {
    return new Promise((resolve, reject) => {
      conv.close(`I don't know how to turn the ${buttonName} ${state}`);
    });
  }
  
  const escapedButtonName = button_name.replace(' ', '_');
  
  return particle.login({
      username: 'ndipatri@gmail.com',
      password: 'XXXXXXXXX'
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



